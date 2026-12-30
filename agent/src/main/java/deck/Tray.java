package deck;

import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.HttpURLConnection;
import java.net.URI;

/** The icon next to the clock, with "Start with Windows". */
final class Tray {
    private static final String RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";

    static boolean start(Runnable open) {
        try {
            if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return false;
            PopupMenu menu = new PopupMenu();
            MenuItem show = new MenuItem("Open Pochitto");
            show.addActionListener(e -> open.run());
            menu.add(show);
            if (System.getProperty("os.name").startsWith("Windows")) {
                CheckboxMenuItem startup = new CheckboxMenuItem("Start with Windows", startsWithWindows());
                startup.addItemListener(e -> {
                    try { setStartsWithWindows(startup.getState()); }
                    catch (Exception failed) { System.out.println("  Could not change start-up: " + failed.getMessage()); }
                });
                menu.add(startup);
            }
            menu.addSeparator();
            MenuItem quit = new MenuItem("Quit");
            quit.addActionListener(e -> System.exit(0));
            menu.add(quit);
            TrayIcon icon = new TrayIcon(picture(), "Pochitto", menu);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> open.run());
            SystemTray.getSystemTray().add(icon);
            return true;
        } catch (Exception | Error e) {
            System.out.println("  No tray icon: " + e.getMessage());
            return false;
        }
    }

    /** Asks an already running Pochitto to open its window. */
    static boolean showRunning(int port) {
        try {
            HttpURLConnection c = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + "/api/show").toURL().openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("X-Deck", "1");
            c.setConnectTimeout(2000);
            c.setReadTimeout(2000);
            return c.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean startsWithWindows() {
        try { return Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, "Pochitto"); }
        catch (Exception | Error e) { return false; }
    }

    private static void setStartsWithWindows(boolean on) throws Exception {
        if (!on) {
            if (startsWithWindows()) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, "Pochitto");
            return;
        }
        String java = new File(System.getProperty("java.home"), "bin\\javaw.exe").getPath();
        String jar = new File(Tray.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath();
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, "Pochitto",
                "\"" + java + "\" --enable-native-access=ALL-UNNAMED -jar \"" + jar + "\" --background");
    }

    private static Image picture() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x101216));
        g.fillRoundRect(0, 0, 64, 64, 18, 18);
        for (int i = 0; i < 4; i++) {
            g.setColor(i == 0 ? new Color(0x9FD8FF) : new Color(0xE9ECF1));
            g.fillRoundRect(10 + (i % 2) * 24, 10 + (i / 2) * 24, 20, 20, 7, 7);
        }
        g.dispose();
        return image;
    }
}
