package PS.caster;

import com.google.gson.JsonObject;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.function.Supplier;

/** CPU / memory / disk snapshot shown on the phone ({@code POST /api/pc-remote/stats}). */
final class StatsPusher implements Runnable {

    private final Supplier<CasterApi> api;
    private volatile boolean running = true;

    StatsPusher(Supplier<CasterApi> api) {
        this.api = api;
    }

    void stop() {
        running = false;
    }

    static String snapshotJson() {
        JsonObject o = new JsonObject();
        o.addProperty("ts", System.currentTimeMillis() / 1000);
        o.addProperty("os", System.getProperty("os.name", ""));
        try {
            o.addProperty("host", java.net.InetAddress.getLocalHost().getHostName());
        } catch (Exception ignored) {
            // no host name
        }
        try {
            var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                o.addProperty("monitors", java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length);
            }
            double cpu = os.getCpuLoad();
            if (cpu >= 0) {
                o.addProperty("cpu_pct", Math.round(cpu * 1000.0) / 10.0);
            }
            long total = os.getTotalMemorySize();
            long free = os.getFreeMemorySize();
            if (total > 0) {
                o.addProperty("mem_pct", Math.round((total - free) * 1000.0 / total) / 10.0);
                o.addProperty("mem_used_mb", (total - free) / (1024 * 1024));
                o.addProperty("mem_total_mb", total / (1024 * 1024));
            }
        } catch (Throwable ignored) {
            // statistics not available on this JVM
        }
        try {
            String drive = System.getenv("SystemDrive");
            File root = new File(drive != null ? drive + "\\" : "/");
            long total = root.getTotalSpace();
            if (total > 0) {
                long free = root.getUsableSpace();
                o.addProperty("disk_pct", Math.round((total - free) * 1000.0 / total) / 10.0);
                o.addProperty("disk_free_gb", Math.round(free * 10.0 / (1024.0 * 1024 * 1024)) / 10.0);
            }
        } catch (Exception ignored) {
            // no disk info
        }
        return o.toString();
    }

    @Override
    public void run() {
        try {
            while (running) {
                CasterApi a = api.get();
                if (a != null) {
                    try {
                        a.postJson("/api/pc-remote/stats", snapshotJson(), 2500);
                    } catch (java.io.IOException ignored) {
                        // phone not reachable right now
                    }
                }
                Thread.sleep(5000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
