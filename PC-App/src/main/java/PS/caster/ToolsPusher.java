package PS.caster;

import com.google.gson.JsonObject;

import java.util.function.Supplier;

/**
 * Feeds the phone's task manager and app launcher: it asks {@code GET /api/pc-remote/features} what the phone
 * currently has open and only then collects and posts the process list ({@code tasks}) or the application list
 * ({@code apps}) to {@code POST /api/pc-remote/data}.
 */
final class ToolsPusher implements Runnable {

    private final Supplier<CasterApi> api;
    private final CasterTools tools;
    private volatile boolean running = true;
    private long lastAppsAt;
    private final Object wake = new Object();
    private boolean poked;

    ToolsPusher(Supplier<CasterApi> api, CasterTools tools) {
        this.api = api;
        this.tools = tools;
    }

    void stop() {
        running = false;
        poke();
    }

    /**
     * The phone has just opened the task manager or the app list (it says so with {@code tools:now}): look at once
     * instead of waiting for the next regular check.
     */
    void poke() {
        synchronized (wake) {
            poked = true;
            wake.notifyAll();
        }
    }

    private void pause(long ms) throws InterruptedException {
        synchronized (wake) {
            if (!poked) {
                wake.wait(ms);
            }
            poked = false;
        }
    }

    @Override
    public void run() {
        try {
            while (running) {
                long sleep = 500; // a tiny request; a phone that says "look now" does not have to wait for it
                CasterApi a = api.get();
                if (a != null) {
                    try {
                        CasterApi.Result r = a.get("/api/pc-remote/features", 2500);
                        if (r.ok()) {
                            JsonObject f = r.json();
                            boolean tasks = flag(f, "tasks");
                            boolean apps = flag(f, "apps");
                            if (tasks) {
                                a.postJson("/api/pc-remote/data", tools.currentProcessesJson(), 4000);
                                sleep = 1000; // the numbers on the phone move about once a second
                            }
                            long now = System.currentTimeMillis();
                            if (!apps) {
                                lastAppsAt = 0; // send at once the next time the list is opened
                            } else if (now - lastAppsAt > 8000) {
                                lastAppsAt = now;
                                a.postJson("/api/pc-remote/data", tools.applicationsJson(), 4000);
                            }
                        }
                    } catch (java.io.IOException ignored) {
                        // phone not reachable right now
                    } catch (RuntimeException e) {
                        System.out.println("Caster: tools update failed: " + e.getClass().getSimpleName());
                    }
                }
                pause(sleep);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean flag(JsonObject o, String k) {
        try {
            return o.has(k) && o.get(k).getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
