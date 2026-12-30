package deck;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** The app was called PocketDeck before 0.4.0. Bring buttons, themes and start-up data across once. */
final class Migrate {
    static void fromPocketDeck(Path dir) {
        Path old = dir.resolveSibling(dir.getFileName().toString().startsWith(".") ? ".pocketdeck" : "PocketDeck");
        if (Files.exists(dir.resolve("config.json")) || !Files.exists(old.resolve("config.json"))) return;
        try {
            Files.createDirectories(dir.resolve("themes"));
            for (String name : List.of("config.json", "paired.json"))
                if (Files.exists(old.resolve(name))) Files.copy(old.resolve(name), dir.resolve(name));
            if (Files.isDirectory(old.resolve("themes")))
                try (DirectoryStream<Path> themes = Files.newDirectoryStream(old.resolve("themes"), "*.json")) {
                    for (Path t : themes) Files.copy(t, dir.resolve("themes").resolve(t.getFileName()));
                }
            System.out.println("  Brought your buttons over from PocketDeck.");
        } catch (IOException e) {
            System.out.println("  Could not copy the old settings: " + e.getMessage());
        }
    }
}
