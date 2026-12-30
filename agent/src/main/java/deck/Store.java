package deck;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Settings, paired phones and custom themes, all kept as plain JSON files. */
public class Store {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path dir, configFile, tokensFile, themesDir;
    private JsonObject config;
    private final Set<String> tokens = new HashSet<>();

    public Store(Path dir) throws IOException {
        this.dir = dir;
        configFile = dir.resolve("config.json");
        tokensFile = dir.resolve("paired.json");
        themesDir = dir.resolve("themes");
        Files.createDirectories(themesDir);
        if (Files.exists(configFile)) config = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        else { config = JsonParser.parseString(resource("/default-config.json")).getAsJsonObject(); write(configFile, GSON.toJson(config)); }
        if (!config.has("version")) upgrade();
        if (!config.has("serverId")) {
            config.addProperty("serverId", UUID.randomUUID().toString());
            write(configFile, GSON.toJson(config));
        }
        if (Files.exists(tokensFile))
            for (JsonElement e : JsonParser.parseString(Files.readString(tokensFile)).getAsJsonArray()) tokens.add(e.getAsString());
    }

    /** Version 1 had no Apps page. Add one and keep everything the user already set up. */
    private void upgrade() throws IOException {
        Files.copy(configFile, dir.resolve("config-v1-backup.json"), StandardCopyOption.REPLACE_EXISTING);
        JsonObject fresh = JsonParser.parseString(resource("/default-config.json")).getAsJsonObject();
        JsonArray pages = new JsonArray();
        pages.add(fresh.getAsJsonArray("pages").get(0));
        pages.addAll(config.getAsJsonArray("pages"));
        config.add("pages", pages);
        config.addProperty("version", 2);
        write(configFile, GSON.toJson(config).replace("#8b7cff", "#8ea6cc"));
        config = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
    }

    public synchronized String serverId() { return config.get("serverId").getAsString(); }

    /** Puts an app on a tile of an Apps page, or clears it. This is all a phone may change. */
    public synchronized void assign(String buttonId, String ref, String name) throws IOException {
        JsonObject next = config();
        for (JsonElement p : next.getAsJsonArray("pages")) {
            JsonObject page = p.getAsJsonObject();
            if (!page.has("kind") || !"apps".equals(page.get("kind").getAsString())) continue;
            for (JsonElement b : page.getAsJsonArray("buttons")) {
                JsonObject button = b.getAsJsonObject();
                if (!button.get("id").getAsString().equals(buttonId)) continue;
                button.addProperty("label", name);
                button.addProperty("icon", "app");
                if (ref.isEmpty()) button.remove("action");
                else {
                    JsonObject action = new JsonObject();
                    action.addProperty("type", "app");
                    action.addProperty("value", ref);
                    button.add("action", action);
                }
                save(next);
                return;
            }
        }
        throw new IllegalArgumentException("That tile is not on an Apps page");
    }

    public synchronized JsonObject config() { return config.deepCopy(); }

    public synchronized void save(JsonObject next) throws IOException {
        if (!next.has("pages") || !next.get("pages").isJsonArray() || next.getAsJsonArray("pages").isEmpty())
            throw new IllegalArgumentException("A config needs at least one page");
        for (JsonElement p : next.getAsJsonArray("pages"))
            if (!p.isJsonObject() || !p.getAsJsonObject().has("buttons") || !p.getAsJsonObject().get("buttons").isJsonArray())
                throw new IllegalArgumentException("Every page needs a list of buttons");
        JsonObject copy = next.deepCopy();
        copy.addProperty("version", 2);
        if (!copy.has("serverId")) copy.add("serverId", config.get("serverId"));
        write(configFile, GSON.toJson(copy));
        config = copy;
    }

    /** The action stored for a button. Phones send only ids, never actions. */
    public synchronized JsonObject actionFor(String buttonId) {
        for (JsonElement p : config.getAsJsonArray("pages"))
            for (JsonElement b : p.getAsJsonObject().getAsJsonArray("buttons")) {
                JsonObject button = b.getAsJsonObject();
                if (button.has("id") && button.get("id").getAsString().equals(buttonId) && button.has("action"))
                    return button.getAsJsonObject("action").deepCopy();
            }
        return null;
    }

    public synchronized boolean isPaired(String token) { return token != null && tokens.contains(token); }

    public synchronized void addToken(String token) throws IOException {
        tokens.add(token);
        write(tokensFile, GSON.toJson(tokens));
    }

    public synchronized void forgetAll() throws IOException {
        tokens.clear();
        write(tokensFile, "[]");
    }

    public JsonArray themes() throws IOException {
        JsonArray all = JsonParser.parseString(resource("/themes.json")).getAsJsonArray();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(themesDir, "*.json")) {
            for (Path f : files) {
                try {
                    JsonObject t = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                    if (t.has("id") && t.has("name") && t.has("vars")) all.add(t);
                } catch (Exception e) { System.out.println("  Skipped theme " + f.getFileName() + ": " + e.getMessage()); }
            }
        }
        return all;
    }

    static String resource(String name) throws IOException {
        try (InputStream in = Store.class.getResourceAsStream(name)) {
            return new String(Objects.requireNonNull(in, name).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void write(Path file, String text) throws IOException {
        Path tmp = dir.resolve(file.getFileName() + ".tmp");
        Files.writeString(tmp, text);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
