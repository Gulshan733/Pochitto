package deck;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;

/** Shows the editor in a window of its own: Edge (part of Windows) without tabs or an address bar. */
final class AppWindow {
    static void open(String url, Path data) {
        try {
            if (System.getProperty("os.name").startsWith("Windows")) {
                try { if (Windows.focusOwn()) return; }
                catch (Throwable e) { System.out.println("  Could not look for the window: " + e); }
                File browser = find();
                if (browser != null) {
                    // A separate profile keeps it apart from your own browsing and history.
                    new ProcessBuilder(List.of(browser.getPath(), "--app=" + url, "--user-data-dir=" + data.resolve("window"),
                            "--window-size=1200,860", "--no-first-run", "--no-default-browser-check", "--disable-sync")).start();
                    return;
                }
            }
            Desktop.getDesktop().browse(URI.create(url));
        } catch (Exception e) {
            System.out.println("  Could not open the window. Open this address instead: " + url);
        }
    }

    private static File find() {
        for (String exe : new String[] {"Microsoft\\Edge\\Application\\msedge.exe", "Google\\Chrome\\Application\\chrome.exe"})
            for (String variable : new String[] {"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"}) {
                String root = System.getenv(variable);
                if (root != null && new File(root, exe).isFile()) return new File(root, exe);
            }
        return null;
    }
}
