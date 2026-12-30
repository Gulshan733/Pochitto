package deck;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;
import java.util.concurrent.*;

/** Talks to helper.ps1, which knows Windows volume and "now playing". One command at a time. */
class Helper {
    private final Path dir;
    private final boolean windows = System.getProperty("os.name").toLowerCase().startsWith("windows");
    /** A JSON file that stands in for Windows, for tests and screenshots on other systems. */
    private final String fake = System.getProperty("deck.fakeLive");
    private Process process;
    private BufferedWriter in;
    private BlockingQueue<String> out;
    private JsonObject cached, fakeState;
    private long cachedAt, retryAt;
    private String artFor = "";
    private byte[] art;

    Helper(Path dir) { this.dir = dir; }

    /** Volume levels and the current song. Several phones asking at once share one answer. */
    synchronized JsonObject state() throws Exception {
        if (fake != null) return fake().deepCopy();
        if (cached == null || System.currentTimeMillis() - cachedAt > 700) {
            cached = ask("state");
            cachedAt = System.currentTimeMillis();
        }
        return cached.deepCopy();
    }

    synchronized void setVolume(String target, int level) throws Exception {
        if (!target.equals("speaker") && !target.equals("music") && !target.equals("mic")) throw new IllegalArgumentException("Unknown volume");
        int percent = Math.max(0, Math.min(100, level));
        if (fake != null) {
            if (fake().get(target).isJsonObject()) fake().getAsJsonObject(target).addProperty("level", percent);
            return;
        }
        ask("set " + target + " " + percent);
        cached = null;
    }

    /** Cover picture of the song with this name, or null. */
    synchronized byte[] art(String track) throws Exception {
        if (!track.equals(artFor)) {
            JsonElement data = fake != null ? fake().get("art") : ask("art").get("art");
            art = data == null || data.isJsonNull() ? null : Base64.getDecoder().decode(data.getAsString());
            // A cover can arrive a moment after the song title, so only remember one that was found.
            if (art != null) artFor = track;
        }
        return art;
    }

    private JsonObject fake() throws IOException {
        if (fakeState == null) fakeState = JsonParser.parseString(Files.readString(Path.of(fake))).getAsJsonObject();
        return fakeState;
    }

    private JsonObject ask(String command) throws Exception {
        if (!windows) throw new IllegalStateException("Volume control needs Windows");
        if (process == null || !process.isAlive()) start();
        in.write(command + "\n");
        in.flush();
        String line = out.poll(8, TimeUnit.SECONDS);
        if (line == null) { stop(); throw new IOException("Windows did not answer"); }
        JsonObject reply = JsonParser.parseString(line.replace("\uFEFF", "")).getAsJsonObject();
        if (reply.has("error")) throw new IOException(reply.get("error").getAsString());
        return reply;
    }

    private void start() throws Exception {
        // Do not hammer PowerShell if it keeps failing, for example when a policy blocks it.
        if (System.currentTimeMillis() < retryAt) throw new IOException("Volume control is not available");
        retryAt = System.currentTimeMillis() + 10_000;
        Path script = dir.resolve("helper.ps1");
        Files.writeString(script, "\uFEFF" + Store.resource("/helper.ps1"));
        process = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        in = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        Thread pump = new Thread(() -> {
            try { for (String line; (line = reader.readLine()) != null; ) lines.add(line); }
            catch (IOException ignored) { }
        }, "helper");
        pump.setDaemon(true);
        pump.start();
        out = lines;
        // The first answer is slow: PowerShell compiles the audio code.
        in.write("state\n");
        in.flush();
        if (lines.poll(30, TimeUnit.SECONDS) == null) { stop(); throw new IOException("Volume control did not start"); }
    }

    private void stop() {
        if (process != null) process.destroyForcibly();
        process = null;
    }
}
