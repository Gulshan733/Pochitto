package deck;

import java.io.PrintStream;
import java.net.*;
import java.nio.file.*;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        int port = 8765;
        boolean openEditor = true;
        Path dir = defaultDir();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--port")) port = Integer.parseInt(args[++i]);
            else if (args[i].equals("--data")) dir = Path.of(args[++i]);
            else if (args[i].equals("--no-browser") || args[i].equals("--background")) openEditor = false;
        }
        // Started without a console (from the Start menu), so keep a log file instead.
        if (ProcessHandle.current().info().command().orElse("").toLowerCase().endsWith("javaw.exe")) {
            Files.createDirectories(dir);
            PrintStream log = new PrintStream(Files.newOutputStream(dir.resolve("log.txt")), true, "UTF-8");
            System.setOut(log);
            System.setErr(log);
        }
        if (dir.equals(defaultDir())) Migrate.fromPocketDeck(dir);
        Store store = new Store(dir);
        Apps apps = new Apps(dir);
        Web web = new Web(store, new Actions(apps), apps, new Helper(dir), port);
        try { web.start(); }
        catch (BindException e) {
            if (Tray.showRunning(port)) System.exit(0);
            System.out.println("\n  Port " + port + " is used by another program.\n");
            System.exit(1);
        }
        Links.start(port);
        Thread scan = new Thread(() -> { apps.scan(); web.changed(); }, "apps");
        scan.setDaemon(true);
        scan.start();

        String editor = "http://127.0.0.1:" + port + "/editor#key=" + web.adminKey();
        Path data = dir;
        Runnable openWindow = () -> AppWindow.open(editor, data);
        web.onShow(openWindow);
        boolean tray = Tray.start(openWindow);
        System.out.println("\n  Pochitto is running.\n");
        System.out.println("  On the phone, enter one of these addresses:");
        for (String ip : lanAddresses()) System.out.println("      " + ip + ":" + port);
        System.out.println("\n  The app finds this computer by itself on USB or Wi-Fi.");
        System.out.println("\n  Pairing code:  " + web.pairingCode());
        System.out.println("\n  Editor (this computer only):\n      " + editor);
        System.out.println(tray ? "\n  Pochitto is also in the system tray, near the clock.\n" : "\n  Keep this window open. Press Ctrl+C to stop.\n");
        if (openEditor) openWindow.run();
    }

    private static Path defaultDir() {
        String appData = System.getenv("APPDATA");
        return appData != null ? Path.of(appData, "Pochitto") : Path.of(System.getProperty("user.home"), ".pochitto");
    }

    static List<String> lanAddresses() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isVirtual()) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses()))
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) out.add(a.getHostAddress());
            }
        } catch (SocketException ignored) { }
        return out;
    }
}
