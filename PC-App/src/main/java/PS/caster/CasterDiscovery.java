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

    /** Adapters that exist only inside this PC (virtual machines, WSL, containers): the phone cannot be on them. */
    static boolean looksVirtual(String adapterName) {
        String n = adapterName == null ? "" : adapterName.toLowerCase(java.util.Locale.ROOT);
        return n.contains("vethernet") || n.contains("hyper-v") || n.contains("vmware") || n.contains("virtualbox")
                || n.contains("vbox") || n.contains("docker") || n.contains("wsl") || n.contains("loopback")
                || n.contains("tap-") || n.contains("tailscale") || n.contains("zerotier");
    }

    /**
     * Every private IPv4 address of this PC, the ones on real network cards first. A PC on Ethernet and Wi-Fi at the
     * same time has two: the phone can only reach the one on its own network, so the QR code carries all of them.
     */
    static List<String> localAddresses() {
        List<String> real = new ArrayList<>();
        List<String> virtual = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                List<String> into = looksVirtual(ni.getDisplayName()) || looksVirtual(ni.getName()) ? virtual : real;
                for (InetAddress ia : Collections.list(ni.getInetAddresses())) {
                    if (ia instanceof Inet4Address && ia.isSiteLocalAddress() && !into.contains(ia.getHostAddress())) {
                        into.add(ia.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
            // no network
        }
        real.addAll(virtual);
        return real;
    }

    /** This PC's first (most likely) private IPv4 address, or null. */
    static String localAddress() {
        List<String> all = localAddresses();
        return all.isEmpty() ? null : all.get(0);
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
