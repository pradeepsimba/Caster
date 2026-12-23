package PS.caster;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Finds Caster phones on the local network by asking every address of the /24 networks this PC is on. */
final class CasterDiscovery {
    private CasterDiscovery() {}

    record Found(String host, int port, String name) {}

    /** The first three bytes ("192.168.1.") of every private IPv4 network this PC has an address in. */
    static List<String> localPrefixes() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress ia : Collections.list(ni.getInetAddresses())) {
                    if (ia instanceof Inet4Address && ia.isSiteLocalAddress()) {
                        String[] p = ia.getHostAddress().split("\\.");
                        String prefix = p[0] + "." + p[1] + "." + p[2] + ".";
                        if (!out.contains(prefix)) {
                            out.add(prefix);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // no network
        }
        return out;
    }

    /** This PC's first private IPv4 address (what the phone should connect to), or null. */
    static String localAddress() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress ia : Collections.list(ni.getInetAddresses())) {
                    if (ia instanceof Inet4Address && ia.isSiteLocalAddress()) {
                        return ia.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
            // no network
        }
        return null;
    }

    static List<Found> scan(int port) {
        List<Found> found = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(48, r -> {
            Thread t = new Thread(r, "Caster scan");
            t.setDaemon(true);
            return t;
        });
        try {
            List<Future<?>> jobs = new ArrayList<>();
            for (String prefix : localPrefixes()) {
                for (int i = 1; i < 255; i++) {
                    String host = prefix + i;
                    jobs.add(pool.submit(() -> {
                        String name = CasterApi.ping(host, port, 700);
                        if (name != null) {
                            found.add(new Found(host, port, name));
                        }
                    }));
                }
            }
            for (Future<?> f : jobs) {
                try {
                    f.get(30, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                    // slow host: skip
                }
            }
        } finally {
            pool.shutdownNow();
        }
        return new ArrayList<>(found);
    }
}
