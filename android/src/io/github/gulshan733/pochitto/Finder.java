package io.github.gulshan733.pochitto;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.InterfaceAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Looks for the computer over the USB cable and over Wi-Fi. Call off the main thread. */
final class Finder {
    static final int PORT = 8765;
    static final int DISCOVERY_PORT = 8766;
    static final String USB = "127.0.0.1:" + PORT;
    static final int AUTO = 0, CABLE = 1, WIFI = 2;

    /** Returns "host:port" of a running Pochitto, or null. */
    static String find(int mode, String saved) {
        // The cable wins when both work: it is faster and does not depend on the network.
        if (mode != WIFI && answers(USB)) return USB;
        if (mode == CABLE) return null;
        if (saved.length() > 0 && !saved.equals(USB) && answers(saved)) return saved;
        for (String found : broadcast()) if (answers(found)) return found;
        return null;
    }

    static boolean answers(String address) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http://" + address + "/api/hello").openConnection(Proxy.NO_PROXY);
            c.setConnectTimeout(900);
            c.setReadTimeout(900);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[256];
            int n;
            while ((n = in.read(buffer)) > 0 && out.size() < 2048) out.write(buffer, 0, n);
            in.close();
            return out.toString("UTF-8").contains("pochitto");
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static List<String> broadcast() {
        List<String> found = new ArrayList<String>();
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(1200);
            byte[] ask = "POCHITTO?".getBytes("UTF-8");
            List<InetAddress> targets = new ArrayList<InetAddress>();
            targets.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InterfaceAddress a : n.getInterfaceAddresses())
                    if (a.getBroadcast() != null) targets.add(a.getBroadcast());
            for (InetAddress target : targets) {
                try { socket.send(new DatagramPacket(ask, ask.length, target, DISCOVERY_PORT)); } catch (Exception ignored) { }
            }
            byte[] buffer = new byte[64];
            while (found.size() < 4) {
                DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                socket.receive(reply);
                String text = new String(reply.getData(), 0, reply.getLength(), "UTF-8");
                if (!text.startsWith("POCHITTO ")) continue;
                String address = reply.getAddress().getHostAddress() + ":" + Integer.parseInt(text.substring(11).trim());
                if (!found.contains(address)) found.add(address);
            }
        } catch (Exception done) {
            // A timeout ends the search.
        } finally {
            if (socket != null) socket.close();
        }
        return found;
    }
}
