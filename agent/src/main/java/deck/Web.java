package deck;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** HTTP server: the web screens, the API, and a server-sent event stream for live updates. */
public class Web {
    private static final int MAX_BODY = 1_000_000;
    private final Store store;
    private final Actions actions;
    private final Apps apps;
    private final Helper helper;
    private final int port;
    private final SecureRandom random = new SecureRandom();
    private final String adminKey = newSecret();
    private volatile String code = newCode();
    private volatile Runnable show = () -> { };
    private int wrongGuesses;
    private long lockedUntil;
    private final List<BlockingQueue<String>> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService runner = Executors.newSingleThreadExecutor();

    public Web(Store store, Actions actions, Apps apps, Helper helper, int port) { this.store = store; this.actions = actions; this.apps = apps; this.helper = helper; this.port = port; }
    public void changed() { listeners.forEach(q -> q.offer("config")); }
    public String adminKey() { return adminKey; }
    public String pairingCode() { return code; }
    public void onShow(Runnable action) { show = action; }

    public void start() throws IOException {
        // Without this the reply can sit for 40 ms waiting on TCP.
        System.setProperty("sun.net.httpserver.nodelay", "true");
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    private void handle(HttpExchange x) throws IOException {
        try {
            String path = x.getRequestURI().getPath();
            if (path.startsWith("/api/")) api(x, path);
            else file(x, path);
        } catch (IllegalArgumentException | IllegalStateException | JsonParseException e) {
            send(x, 400, error(e.getMessage()));
        } catch (Exception e) {
            System.out.println("  Request failed: " + e);
            send(x, 500, error("Something went wrong on the computer"));
        } finally {
            x.close();
        }
    }

    private void api(HttpExchange x, String path) throws Exception {
        boolean post = x.getRequestMethod().equals("POST");
        // A custom header cannot be sent cross-site without a CORS preflight, which is never granted.
        if (post && !"1".equals(x.getRequestHeaders().getFirst("X-Deck"))) { send(x, 403, error("Forbidden")); return; }

        if (path.equals("/api/pair") && post) { pair(x); return; }
        // A second copy of the program asks the running one to show its window.
        if (path.equals("/api/show") && post && x.getRemoteAddress().getAddress().isLoopbackAddress()) { show.run(); send(x, 200, ok()); return; }
        if (path.equals("/api/hello") && !post) {
            JsonObject out = new JsonObject();
            out.addProperty("app", "pochitto");
            out.addProperty("id", store.serverId());
            send(x, 200, out);
            return;
        }
        // Images cannot send headers, so icons take the credentials in the address.
        if (path.equals("/api/icon") && !post) { icon(x); return; }
        if (path.equals("/api/art") && !post) { art(x); return; }
        boolean admin = isAdmin(x);
        String token = x.getRequestHeaders().getFirst("X-Token");
        if (path.equals("/api/events")) token = query(x, "token");
        if (!admin && !store.isPaired(token)) { send(x, 401, error("Not paired")); return; }

        if (path.equals("/api/state") && !post) {
            JsonObject out = new JsonObject();
            out.add("config", admin ? store.config() : publicConfig(store.config()));
            out.add("themes", store.themes());
            if (admin) {
                out.addProperty("code", code);
                out.addProperty("usb", Links.usbStatus());
                JsonArray ips = new JsonArray();
                Main.lanAddresses().forEach(ip -> ips.add(ip + ":" + port));
                out.add("addresses", ips);
            }
            send(x, 200, out);
        } else if (path.equals("/api/apps") && !post) {
            JsonObject out = new JsonObject();
            out.add("apps", apps.list());
            send(x, 200, out);
        } else if (path.equals("/api/assign") && post) {
            JsonObject in = body(x);
            String ref = in.get("ref").getAsString();
            String name = ref.isEmpty() ? "" : apps.nameOf(ref);
            if (name == null) { send(x, 400, error("That app is not available on this PC")); return; }
            store.assign(in.get("id").getAsString(), ref, name);
            changed();
            send(x, 200, ok());
        } else if (path.equals("/api/events") && !post) {
            events(x);
        } else if (path.equals("/api/press") && post) {
            JsonObject action = store.actionFor(body(x).get("id").getAsString());
            if (action == null) { send(x, 404, error("That button has no action")); return; }
            long start = System.nanoTime();
            try {
                runner.submit(() -> { actions.run(action); return null; }).get(20, TimeUnit.SECONDS);
                System.out.println("  " + action.get("type").getAsString() + " done in " + (System.nanoTime() - start) / 1_000_000 + " ms");
                send(x, 200, ok());
            } catch (ExecutionException e) {
                send(x, 500, error(e.getCause().getMessage()));
            }
        } else if (path.equals("/api/live") && !post) {
            try { send(x, 200, helper.state()); }
            catch (java.io.IOException | IllegalStateException e) { send(x, 503, error(e.getMessage())); }
        } else if (path.equals("/api/volume") && post) {
            JsonObject in = body(x);
            helper.setVolume(in.get("target").getAsString(), in.get("level").getAsInt());
            send(x, 200, ok());
        } else if (path.equals("/api/media") && post) {
            String key = body(x).get("key").getAsString();
            if (!java.util.Set.of("playpause", "next", "previous").contains(key)) { send(x, 400, error("Unknown control")); return; }
            JsonObject action = new JsonObject();
            action.addProperty("type", "media");
            action.addProperty("value", key);
            actions.run(action);
            send(x, 200, ok());
        } else if (path.equals("/api/config") && post && admin) {
            store.save(body(x));
            listeners.forEach(q -> q.offer("config"));
            send(x, 200, ok());
        } else if (path.equals("/api/forget") && post && admin) {
            store.forgetAll();
            code = newCode();
            listeners.forEach(q -> q.offer("config"));
            send(x, 200, ok());
        } else {
            send(x, 404, error("Not found"));
        }
    }

    /** Phones get what they need to draw buttons, not the paths and commands behind them. */
    static JsonObject publicConfig(JsonObject config) {
        config.remove("serverId");
        for (JsonElement p : config.getAsJsonArray("pages"))
            for (JsonElement b : p.getAsJsonObject().getAsJsonArray("buttons")) {
                JsonObject button = b.getAsJsonObject();
                if (!button.has("action")) { button.addProperty("empty", true); continue; }
                JsonObject action = button.remove("action").getAsJsonObject();
                if ("page".equals(action.get("type").getAsString())) button.add("goTo", action.get("value"));
                if ("app".equals(action.get("type").getAsString())) button.add("app", action.get("value"));
            }
        return config;
    }

    private void icon(HttpExchange x) throws IOException {
        String key = query(x, "key");
        boolean allowed = store.isPaired(query(x, "token"))
                || key != null && x.getRemoteAddress().getAddress().isLoopbackAddress() && MessageDigest.isEqual(key.getBytes(), adminKey.getBytes());
        if (!allowed) { send(x, 401, error("Not paired")); return; }
        String ref = query(x, "ref");
        java.nio.file.Path file = ref == null ? null : apps.icon(ref);
        if (file == null) { send(x, 404, error("No icon")); return; }
        byte[] bytes = java.nio.file.Files.readAllBytes(file);
        x.getResponseHeaders().set("Content-Type", "image/png");
        x.getResponseHeaders().set("Cache-Control", "max-age=86400");
        x.sendResponseHeaders(200, bytes.length);
        x.getResponseBody().write(bytes);
    }

    /** Cover of the current song. Like app icons, the token travels in the address. */
    private void art(HttpExchange x) throws Exception {
        if (!store.isPaired(query(x, "token"))) { send(x, 401, error("Not paired")); return; }
        String track = query(x, "track");
        byte[] bytes = track == null ? null : helper.art(track);
        if (bytes == null) { send(x, 404, error("No cover")); return; }
        boolean png = bytes.length > 3 && bytes[1] == 'P' && bytes[2] == 'N';
        x.getResponseHeaders().set("Content-Type", png ? "image/png" : "image/jpeg");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(200, bytes.length);
        x.getResponseBody().write(bytes);
    }

    /** Editor access needs the key printed at start-up, a loopback caller and a local Host name. */
    private boolean isAdmin(HttpExchange x) {
        String key = x.getRequestHeaders().getFirst("X-Admin");
        String host = x.getRequestHeaders().getFirst("Host");
        return key != null && MessageDigest.isEqual(key.getBytes(), adminKey.getBytes())
                && x.getRemoteAddress().getAddress().isLoopbackAddress()
                && host != null && (host.startsWith("127.0.0.1:") || host.startsWith("localhost:"));
    }

    private synchronized void pair(HttpExchange x) throws IOException {
        if (System.currentTimeMillis() < lockedUntil) { send(x, 429, error("Too many tries. Wait a minute.")); return; }
        String given = body(x).get("code").getAsString().trim();
        if (!MessageDigest.isEqual(given.getBytes(), code.getBytes())) {
            if (++wrongGuesses >= 5) {
                wrongGuesses = 0;
                lockedUntil = System.currentTimeMillis() + 60_000;
                code = newCode();
                System.out.println("\n  Five wrong codes. New pairing code: " + code);
            }
            send(x, 403, error("Wrong code"));
            return;
        }
        wrongGuesses = 0;
        String token = newSecret();
        store.addToken(token);
        JsonObject out = ok();
        out.addProperty("token", token);
        send(x, 200, out);
    }

    private void events(HttpExchange x) throws IOException {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        listeners.add(queue);
        x.getResponseHeaders().set("Content-Type", "text/event-stream");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(200, 0);
        try (OutputStream out = x.getResponseBody()) {
            out.write("data: hello\n\n".getBytes()); out.flush();
            while (true) {
                String message = queue.poll(10, TimeUnit.SECONDS);
                out.write((message == null ? ": ping\n\n" : "data: " + message + "\n\n").getBytes());
                out.flush();
            }
        } catch (IOException | InterruptedException ignored) {
        } finally {
            listeners.remove(queue);
        }
    }

    private void file(HttpExchange x, String path) throws IOException {
        if (path.equals("/") || path.equals("/editor")) path = "/index.html";
        InputStream in = path.contains("..") ? null : Web.class.getResourceAsStream("/web" + path);
        if (in == null) { send(x, 404, error("Not found")); return; }
        String type = path.endsWith(".js") ? "text/javascript" : path.endsWith(".css") ? "text/css"
                : path.endsWith(".woff2") ? "font/woff2" : path.endsWith(".woff") ? "font/woff"
                : path.endsWith(".svg") ? "image/svg+xml" : "text/html; charset=utf-8";
        byte[] bytes;
        try (in) { bytes = in.readAllBytes(); }
        x.getResponseHeaders().set("Content-Type", type);
        x.getResponseHeaders().set("X-Frame-Options", "DENY");
        x.getResponseHeaders().set("Cache-Control", path.startsWith("/assets/") ? "max-age=31536000" : "no-store");
        x.sendResponseHeaders(200, bytes.length);
        x.getResponseBody().write(bytes);
    }

    private static JsonObject body(HttpExchange x) throws IOException {
        byte[] bytes = x.getRequestBody().readNBytes(MAX_BODY + 1);
        if (bytes.length > MAX_BODY) throw new IllegalArgumentException("Request is too large");
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String query(HttpExchange x, String name) {
        String q = x.getRequestURI().getRawQuery();
        if (q != null) for (String part : q.split("&")) if (part.startsWith(name + "=")) return java.net.URLDecoder.decode(part.substring(name.length() + 1), StandardCharsets.UTF_8);
        return null;
    }

    private static void send(HttpExchange x, int status, JsonObject body) throws IOException {
        byte[] bytes = Store.GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.sendResponseHeaders(status, bytes.length);
        x.getResponseBody().write(bytes);
    }

    private static JsonObject ok() { JsonObject o = new JsonObject(); o.addProperty("ok", true); return o; }
    private static JsonObject error(String message) { JsonObject o = new JsonObject(); o.addProperty("error", message); return o; }
    private String newCode() { return String.format("%06d", new SecureRandom().nextInt(1_000_000)); }
    private String newSecret() {
        byte[] b = new byte[24];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
