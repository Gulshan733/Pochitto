package deck;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Finds the apps installed on this PC, starts them, and fetches their own icons. */
public class Apps {
    private final Path dir, iconDir;
    private final JsonArray catalog;
    private final boolean windows = System.getProperty("os.name").toLowerCase().startsWith("windows");
    private volatile Map<String, String> installed = new LinkedHashMap<>(); // name -> Windows app id
    private volatile Map<String, String> targets = new HashMap<>();   // app id -> program it starts
    private volatile long scannedAt;
    private volatile boolean refreshing;
    /** Programs that start many different apps, so their name identifies none of them. */
    private static final Set<String> HOSTS = Set.of("update.exe", "explorer.exe", "cmd.exe", "powershell.exe", "pwsh.exe", "wscript.exe",
            "rundll32.exe", "msiexec.exe", "java.exe", "javaw.exe", "launcher.exe", "mmc.exe", "control.exe", "chrome_proxy.exe", "msedge_proxy.exe");

    public Apps(Path dir) throws IOException {
        this.dir = dir;
        iconDir = dir.resolve("icons");
        Files.createDirectories(iconDir);
        catalog = JsonParser.parseString(Store.resource("/catalog.json")).getAsJsonArray();
    }

    /** Re-reads the Start menu at most once a minute, then fills in missing icons. */
    public synchronized void scan() {
        if (System.currentTimeMillis() - scannedAt < 60_000) return;
        try {
            String json;
            String fake = System.getProperty("deck.fakeApps"); // used by tests on non-Windows machines
            if (fake != null) json = Files.readString(Path.of(fake));
            else if (windows) json = powershell("[Console]::OutputEncoding=[Text.Encoding]::UTF8; $t=@{}; "
                    + "(New-Object -ComObject Shell.Application).NameSpace('shell:AppsFolder').Items() | ForEach-Object { $t[$_.Path]=$_.ExtendedProperty('System.Link.TargetParsingPath') }; "
                    + "ConvertTo-Json -Compress @(Get-StartApps | ForEach-Object { [pscustomobject]@{Name=$_.Name; AppID=$_.AppID; Exe=$t[$_.AppID]} })");
            else return;
            Map<String, String> found = new LinkedHashMap<>(), exes = new HashMap<>();
            for (JsonElement e : JsonParser.parseString(json.replace("\uFEFF", "").trim()).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("AppID").getAsString();
                found.put(o.get("Name").getAsString(), id);
                if (o.has("Exe") && !o.get("Exe").isJsonNull()) exes.put(id, o.get("Exe").getAsString());
            }
            installed = found;
            targets = exes;
            scannedAt = System.currentTimeMillis();
            if (windows) background(() -> extractIcons(found.values()));
        } catch (Exception e) {
            System.out.println("  Could not list installed apps: " + e.getMessage());
        }
    }

    /** Uses the list it already has; an old list is refreshed behind the caller's back. */
    private void ready() {
        if (scannedAt == 0) scan();
        else if (System.currentTimeMillis() - scannedAt > 60_000 && !refreshing) {
            refreshing = true;
            background(() -> { try { scan(); } finally { refreshing = false; } });
        }
    }

    private interface Job { void run() throws Exception; }

    private static void background(Job job) {
        Thread t = new Thread(() -> {
            try { job.run(); } catch (Exception e) { System.out.println("  " + e.getMessage()); }
        }, "apps");
        t.setDaemon(true);
        t.start();
    }

    static boolean matches(String installedName, String wanted) {
        return Pattern.compile(Pattern.quote(wanted) + "( \\d.*| \\(.*\\)| CE\\b.*| Community.*| Professional.*| Edition.*)?",
                Pattern.CASE_INSENSITIVE).matcher(installedName).matches();
    }

    private String appIdFor(JsonObject entry) {
        for (JsonElement m : entry.getAsJsonArray("match"))
            for (Map.Entry<String, String> app : installed.entrySet())
                if (matches(app.getKey(), m.getAsString())) return app.getValue();
        return null;
    }

    private JsonObject catalogEntry(String id) {
        for (JsonElement e : catalog) if (e.getAsJsonObject().get("id").getAsString().equals(id)) return e.getAsJsonObject();
        return null;
    }

    /** Popular apps first, then everything else found on this PC. */
    public JsonArray list() {
        ready();
        JsonArray out = new JsonArray();
        Set<String> used = new HashSet<>();
        for (JsonElement e : catalog) {
            JsonObject entry = e.getAsJsonObject();
            String appId = appIdFor(entry);
            if (appId != null) used.add(appId);
            out.add(item(entry.get("id").getAsString(), entry.get("name").getAsString(), entry.get("category").getAsString(),
                    appId != null, appId != null || !entry.get("url").getAsString().isEmpty()));
        }
        new TreeMap<>(installed).forEach((name, appId) -> {
            if (!used.contains(appId) && !name.toLowerCase().contains("uninstall"))
                out.add(item("id:" + appId, name, "On this PC", true, true));
        });
        return out;
    }

    private static JsonObject item(String ref, String name, String category, boolean here, boolean available) {
        JsonObject o = new JsonObject();
        o.addProperty("ref", ref);
        o.addProperty("name", name);
        o.addProperty("category", category);
        o.addProperty("installed", here);
        o.addProperty("available", available);
        return o;
    }

    /** Display name for a reference, or null when it cannot be opened on this PC. */
    public String nameOf(String ref) {
        for (JsonElement e : list()) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("ref").getAsString().equals(ref) && o.get("available").getAsBoolean()) return o.get("name").getAsString();
        }
        return null;
    }

    private String appIdOf(String ref) {
        if (ref.startsWith("id:")) return installed.containsValue(ref.substring(3)) ? ref.substring(3) : null;
        JsonObject entry = catalogEntry(ref);
        return entry == null ? null : appIdFor(entry);
    }

    public void launch(String ref) {
        ready();
        String appId = appIdOf(ref);
        JsonObject entry = catalogEntry(ref);
        String url = entry == null ? "" : entry.get("url").getAsString();
        if (appId == null && url.isEmpty())
            throw new IllegalStateException((entry == null ? "That app" : entry.get("name").getAsString()) + " is not installed on this PC");
        if (!windows) { System.out.println("  [preview, not Windows] app " + ref + " -> " + (appId != null ? appId : url)); return; }
        if (appId != null && switchTo(appId, entry)) return;
        Native.open(appId != null ? "shell:AppsFolder\\" + appId : url, null);
    }

    /** Brings an already open window forward; false when there is none, so the app gets started. */
    private boolean switchTo(String appId, JsonObject entry) {
        Set<String> names = new HashSet<>();
        if (entry != null && entry.has("exe")) for (JsonElement e : entry.getAsJsonArray("exe")) names.add(e.getAsString().toLowerCase());
        String target = targets.getOrDefault(appId, "").toLowerCase();
        String file = target.substring(target.lastIndexOf('\\') + 1);
        if (file.endsWith(".exe") && !HOSTS.contains(file)) names.add(file);
        try { return Windows.focus(appId, HOSTS.contains(file) ? "" : target, names); }
        catch (Throwable e) { System.out.println("  Could not switch windows: " + e); return false; }
    }

    public Path icon(String ref) {
        String appId = appIdOf(ref);
        if (appId == null) return null;
        Path file = iconFile(appId);
        return Files.exists(file) ? file : null;
    }

    private Path iconFile(String appId) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(appId.getBytes(StandardCharsets.UTF_8));
            return iconDir.resolve(String.format("%040x", new java.math.BigInteger(1, hash)) + ".png");
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void extractIcons(Collection<String> appIds) throws Exception {
        StringBuilder list = new StringBuilder();
        for (String id : appIds) if (!Files.exists(iconFile(id))) list.append(id).append('\t').append(iconFile(id)).append('\n');
        if (list.length() == 0) return;
        Path script = dir.resolve("icons.ps1"), input = dir.resolve("icons.txt");
        Files.writeString(script, Store.resource("/icons.ps1"));
        Files.writeString(input, list);
        run(List.of("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString(), input.toString()), 90);
    }

    private String powershell(String command) throws Exception {
        return run(List.of("powershell", "-NoProfile", "-Command", command), 30);
    }

    private String run(List<String> command, int seconds) throws Exception {
        Path out = Files.createTempFile(dir, "run", ".txt");
        try {
            Process p = new ProcessBuilder(command).redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(seconds, TimeUnit.SECONDS)) { p.destroyForcibly(); throw new IOException("PowerShell took too long"); }
            return Files.readString(out);
        } finally {
            Files.deleteIfExists(out);
        }
    }
}
