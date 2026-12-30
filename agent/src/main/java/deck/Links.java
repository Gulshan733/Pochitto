package deck;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Keeps both routes to the phone open: the USB cable (adb reverse) and Wi-Fi discovery. */
final class Links {
    static final int DISCOVERY_PORT = 8766;
    private static volatile String usb = "no-adb";

    static String usbStatus() { return usb; }

    static void start(int port) {
        daemon("usb", () -> usbLoop(port));
        daemon("discovery", () -> answerDiscovery(port));
    }

    private static void daemon(String name, Runnable task) {
        Thread t = new Thread(task, name);
        t.setDaemon(true);
        t.start();
    }

    private static String findAdb() {
        String exe = System.getProperty("os.name").toLowerCase().startsWith("windows") ? "adb.exe" : "adb";
        List<String> dirs = new ArrayList<>(Arrays.asList(Objects.toString(System.getenv("PATH"), "").split(File.pathSeparator)));
        String local = System.getenv("LOCALAPPDATA");
        if (local != null) {
            dirs.add(local + "\\Microsoft\\WinGet\\Links");
            dirs.add(local + "\\Android\\Sdk\\platform-tools");
        }
        dirs.add("platform-tools");
        for (String d : dirs) {
            if (d.isEmpty()) continue;
            File f = new File(d, exe);
            if (f.isFile()) return f.getAbsolutePath();
        }
        return null;
    }

    private static void usbLoop(int port) {
        while (true) {
            try {
                String adb = findAdb();
                if (adb == null) usb = "no-adb";
                else {
                    String status = "no-phone";
                    for (String line : run(adb, "devices").split("\\R")) {
                        String[] parts = line.trim().split("\\s+");
                        if (parts.length != 2) continue;
                        if (parts[1].equals("unauthorized")) status = "unauthorized";
                        if (parts[1].equals("device")) {
                            // Re-creating a link that is already there can stall taps, so only add a missing one.
                            if (!run(adb, "-s", parts[0], "reverse", "--list").contains("tcp:" + port))
                                run(adb, "-s", parts[0], "reverse", "tcp:" + port, "tcp:" + port);
                            status = "connected";
                        }
                    }
                    usb = status;
                }
                Thread.sleep(4000);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                usb = "error";
                try { Thread.sleep(10_000); } catch (InterruptedException stop) { return; }
            }
        }
    }

    private static String run(String... command) throws Exception {
        Path out = Files.createTempFile("deck-adb", ".txt");
        try {
            Process p = new ProcessBuilder(command).redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(15, TimeUnit.SECONDS)) p.destroyForcibly();
            return Files.readString(out);
        } finally {
            Files.deleteIfExists(out);
        }
    }

    private static void answerDiscovery(int port) {
        try (DatagramSocket socket = new DatagramSocket(DISCOVERY_PORT)) {
            byte[] buffer = new byte[64];
            while (true) {
                DatagramPacket in = new DatagramPacket(buffer, buffer.length);
                socket.receive(in);
                if (!"POCHITTO?".equals(new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8))) continue;
                byte[] reply = ("POCHITTO " + port).getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(reply, reply.length, in.getSocketAddress()));
            }
        } catch (IOException e) {
            System.out.println("  Wi-Fi auto-discovery is off: " + e.getMessage());
        }
    }
}
