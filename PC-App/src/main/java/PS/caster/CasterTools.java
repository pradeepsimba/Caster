package PS.caster;

import PS.platform.OperatingSystem;
import PS.platform.SystemControl;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.awt.Desktop;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The phone's "PC tools": open a web link, start an application, task manager (list and kill) and one-shot
 * commands. Everything the phone can name is checked first: links must be http(s), applications must be on the
 * list this PC itself reported, a process id must be a number, and commands only run if the user switched
 * "allow commands" on at this PC.
 */
final class CasterTools {

    static final int MAX_OUTPUT = 64 * 1024;
    static final long COMMAND_TIMEOUT_SEC = 30;

    private final SystemControl system = SystemControl.get();
    private final CasterSettings settings;
    private final Supplier<CasterApi> api;
    private final ExecutorService workers = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "Caster tools");
        t.setDaemon(true);
        return t;
    });
    private volatile Set<String> knownApps = Set.of();

    private volatile Runnable toolsPoke = () -> { };

    /** Where {@code tools:now} goes: the running session's {@link ToolsPusher#poke}. */
    void setToolsPoke(Runnable poke) {
        toolsPoke = poke == null ? () -> { } : poke;
    }

    void pokeTools() {
        toolsPoke.run();
    }

    CasterTools(CasterSettings settings, Supplier<CasterApi> api) {
        this.settings = settings;
        this.api = api;
    }

    // ---- open a link ----

    /** The URI if this is a plain http/https link, else null. */
    static URI validUrl(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.isEmpty() || s.length() > 2048) {
            return null;
        }
        try {
            URI u = new URI(s);
            String scheme = u.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                return null;
            }
            if (u.getHost() == null || u.getHost().isBlank()) {
                return null;
            }
            return u;
        } catch (Exception e) {
            return null;
        }
    }

    void openUrl(String text) {
        URI uri = validUrl(text);
        if (uri == null) {
            System.out.println("Caster: refused to open something that is not an http(s) link");
            return;
        }
        workers.execute(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(uri);
                    return;
                }
            } catch (Exception | Error e) {
                System.out.println("Caster: Desktop.browse failed: " + e);
            }
            // the link starts with http(s):// (checked above), so it cannot be taken for an option
            String url = uri.toString();
            try {
                String[] cmd = switch (OperatingSystem.current()) {
                    case WINDOWS -> new String[]{"rundll32", "url.dll,FileProtocolHandler", url};
                    case MAC -> new String[]{"open", url};
                    default -> new String[]{"xdg-open", url};
                };
                new ProcessBuilder(cmd).redirectErrorStream(true).start();
            } catch (Exception e) {
                System.out.println("Caster: cannot open the link: " + e.getClass().getSimpleName());
            }
        });
    }

    // ---- applications ----

    static List<String> parseApplications(String raw) {
        List<String> out = new ArrayList<>();
        if (raw != null) {
            Set<String> seen = new HashSet<>();
            for (String line : raw.split("\\R")) {
                String n = line.trim();
                if (!n.isEmpty() && n.length() <= 300 && seen.add(n)) {
                    out.add(n);
                }
            }
        }
        return out;
    }

    List<String> listApplications() {
        List<String> apps = parseApplications(system.applications());
        knownApps = new HashSet<>(apps);
        return apps;
    }

    void launchApplication(String name) {
        if (name == null) {
            return;
        }
        String n = name.trim();
        if (!knownApps.contains(n)) {
            listApplications(); // the list may have changed since the phone got it
        }
        if (!knownApps.contains(n)) {
            System.out.println("Caster: refused to start an application that is not in the list");
            return;
        }
        system.launchApplication(n);
    }

    // ---- processes ----

    record Proc(long pid, double cpu, double mem, String name) {}

    /** Parses {@code "<pid> <cpu> <ram> <name>"} lines (as SystemControl.processes() returns them). */
    static List<Proc> parseProcesses(String raw) {
        List<Proc> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String line : raw.split("\\R")) {
            String[] p = line.trim().split("\\s+", 4);
            if (p.length < 4) {
                continue;
            }
            try {
                out.add(new Proc(Long.parseLong(p[0]), Double.parseDouble(p[1].replace(',', '.')),
                        Double.parseDouble(p[2].replace(',', '.')), p[3].trim()));
            } catch (NumberFormatException ignored) {
                // not a process line
            }
        }
        return out;
    }

    /** JSON for the phone's task manager: busiest first, at most 250 rows. */
    static String processesJson(List<Proc> procs) {
        List<Proc> sorted = new ArrayList<>(procs);
        sorted.sort((a, b) -> {
            int c = Double.compare(b.cpu(), a.cpu());
            return c != 0 ? c : Double.compare(b.mem(), a.mem());
        });
        JsonArray items = new JsonArray();
        for (Proc p : sorted.subList(0, Math.min(250, sorted.size()))) {
            JsonObject o = new JsonObject();
            o.addProperty("pid", p.pid());
            o.addProperty("name", p.name());
            o.addProperty("cpu", Math.round(p.cpu() * 10.0) / 10.0);
            o.addProperty("mem", Math.round(p.mem() * 10.0) / 10.0);
            items.add(o);
        }
        JsonObject root = new JsonObject();
        root.addProperty("type", "processes");
        root.add("items", items);
        return root.toString();
    }

    String currentProcessesJson() {
        system.refreshMemory();
        return processesJson(parseProcesses(system.processes()));
    }

    String applicationsJson() {
        JsonArray items = new JsonArray();
        listApplications().forEach(items::add);
        JsonObject root = new JsonObject();
        root.addProperty("type", "apps");
        root.add("items", items);
        return root.toString();
    }

    void killProcess(String pid) {
        if (pid == null || !pid.matches("[0-9]{1,10}")) {
            return;
        }
        long n = Long.parseLong(pid);
        if (n <= 4 || n == ProcessHandle.current().pid()) {
            return; // never the system itself or this program
        }
        system.killProcess(pid);
    }

    // ---- commands ----

    record RunResult(String output, int exit, boolean timedOut, boolean truncated) {}

    /** {@code run:<id>:<command line>}: runs it in the background and posts the output back. */
    void runCommand(String arg) {
        int colon = arg.indexOf(':');
        if (colon <= 0) {
            return;
        }
        String id = arg.substring(0, colon);
        String command = arg.substring(colon + 1);
        if (!id.matches("[A-Za-z0-9]{1,24}") || command.isBlank() || command.length() > 4000) {
            return;
        }
        if (!settings.allowCommands) {
            postRunOutput(id, "Running commands is switched off on this PC. Turn on \"Run commands\" on the Controls page of the Caster window.", -1, false, false, true);
            return;
        }
        workers.execute(() -> {
            try {
                RunResult r = runShell(command);
                postRunOutput(id, r.output(), r.exit(), r.timedOut(), r.truncated(), false);
            } catch (Exception e) {
                postRunOutput(id, "Could not run the command: " + e.getMessage(), -1, false, false, true);
            }
        });
    }

    private static Charset consoleCharset() {
        String enc = System.getProperty("native.encoding");
        try {
            if (enc != null) {
                return Charset.forName(enc);
            }
        } catch (Exception ignored) {
            // fall through
        }
        return Charset.defaultCharset();
    }

    /** Runs the line with the platform shell, waits up to 30 s and keeps at most 64 KB of output. */
    static RunResult runShell(String command) throws Exception {
        String[] cmd = OperatingSystem.current() == OperatingSystem.WINDOWS
                ? new String[]{"cmd.exe", "/d", "/c", command}
                : new String[]{"/bin/sh", "-c", command};
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        p.getOutputStream().close();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean[] truncated = {false};
        Thread reader = new Thread(() -> {
            try (InputStream in = p.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    int room = MAX_OUTPUT - out.size();
                    if (room > 0) {
                        out.write(buf, 0, Math.min(room, n));
                    }
                    if (n > room) {
                        truncated[0] = true; // keep draining so the process does not block on a full pipe
                    }
                }
            } catch (Exception ignored) {
                // process ended
            }
        }, "Caster command output");
        reader.setDaemon(true);
        reader.start();
        boolean done = p.waitFor(COMMAND_TIMEOUT_SEC, TimeUnit.SECONDS);
        if (!done) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            p.waitFor(2, TimeUnit.SECONDS);
        }
        reader.join(1500);
        String text = new String(out.toByteArray(), consoleCharset());
        return new RunResult(text, done ? p.exitValue() : -1, !done, truncated[0]);
    }

    private void postRunOutput(String id, String output, int exit, boolean timedOut, boolean truncated, boolean error) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "run_output");
        o.addProperty("id", id);
        o.addProperty("output", output);
        o.addProperty("exit", exit);
        o.addProperty("timedOut", timedOut);
        o.addProperty("truncated", truncated);
        o.addProperty("error", error);
        CasterApi a = api.get();
        if (a == null) {
            return;
        }
        try {
            a.postJson("/api/pc-remote/data", o.toString(), 5000);
        } catch (Exception e) {
            System.out.println("Caster: could not send the command output: " + e.getClass().getSimpleName());
        }
    }

    void shutdown() {
        workers.shutdownNow();
    }

    static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
