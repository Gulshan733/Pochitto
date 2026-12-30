package deck;

import com.google.gson.*;
import java.util.*;

/** Turns a stored action into something that happens on the computer. */
public class Actions {
    private final Apps apps;
    public Actions(Apps apps) { this.apps = apps; }

    private final boolean windows = System.getProperty("os.name").toLowerCase().startsWith("windows");

    public void run(JsonObject action) throws Exception { run(action, 0); }

    private void run(JsonObject action, int depth) throws Exception {
        String type = action.get("type").getAsString();
        if (type.equals("multi")) {
            if (depth > 0) throw new IllegalArgumentException("A multi action cannot contain another");
            for (JsonElement step : action.getAsJsonArray("steps")) { run(step.getAsJsonObject(), 1); Thread.sleep(150); }
            return;
        }
        String value = action.has("value") ? action.get("value").getAsString() : "";
        if (type.equals("app")) { apps.launch(value); return; }
        if (type.equals("page")) return; // handled on the phone
        if (type.equals("wait")) { Thread.sleep(Math.min(10_000, Math.max(0, Long.parseLong(value.trim())))); return; }

        List<Integer> keys = type.equals("hotkey") ? Keys.parse(value) : type.equals("media") ? List.of(Keys.media(value)) : null;
        if (type.equals("url") && !value.matches("(?i)https?://.+")) throw new IllegalArgumentException("Links must start with http:// or https://");
        if (keys == null && !Set.of("open", "url", "text", "command").contains(type))
            throw new IllegalArgumentException("Unknown action: " + type);
        if (!windows) { System.out.println("  [preview, not Windows] " + type + " " + value); return; }

        switch (type) {
            case "hotkey", "media" -> Native.chord(keys);
            case "text" -> Native.type(value);
            case "url" -> Native.open(value, null);
            case "open" -> Native.open(value, action.has("args") ? action.get("args").getAsString() : null);
            case "command" -> new ProcessBuilder("cmd", "/c", value).inheritIO().start();
            default -> throw new IllegalStateException(type);
        }
    }
}
