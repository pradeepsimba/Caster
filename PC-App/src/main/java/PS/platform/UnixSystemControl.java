package PS.platform;

import PS.remotecontrolpc.nativecodes;

import java.util.ArrayList;
import java.util.List;

/** What Linux and macOS have in common: the process list (via {@code ps}) and killing a process. */
abstract class UnixSystemControl implements SystemControl {

    private static final long PROCESS_REFRESH_MS = 3000;

    /** See {@link Cmd#async}. */
    static void async(Runnable action) {
        Cmd.async(action);
    }

    interface NativeCall {
        void run() throws Throwable;
    }

    private static volatile boolean nativeFailed;

    /** True if libpsfe is loaded and has not misbehaved: then it does the work, otherwise the command line tools. */
    static boolean nativeUsable() {
        return nativecodes.isAvailable() && !nativeFailed;
    }

    /** Runs a call into libpsfe. Returns false (and stops using libpsfe) if it is missing or throws. */
    static boolean tryNative(NativeCall call) {
        if (!nativeUsable()) {
            return false;
        }
        try {
            call.run();
            return true;
        } catch (Throwable t) {
            System.out.println("Caster: native call failed, switching to command line tools: " + t);
            nativeFailed = true;
            return false;
        }
    }

    /** Names of the installed applications from the .desktop files / .app folders (used without libpsfe). */
    abstract String applicationsFallback();

    @Override
    public final String applications() {
        if (nativeUsable()) {
            try {
                String apps = nativecodes.appname();
                return apps == null ? "" : apps;
            } catch (Throwable t) {
                System.out.println("Caster: native application list failed, using files: " + t);
                nativeFailed = true;
            }
        }
        return applicationsFallback();
    }

    /** Fallback when libpsfe cannot start the application (macOS: {@code open -a}). */
    void launchApplicationFallback(String name) {
        System.out.println("Caster: cannot start applications without the native library on this system");
    }

    @Override
    public final void launchApplication(String name) {
        if (name == null || name.isBlank() || name.length() > 300 || name.startsWith("-")) {
            return;
        }
        async(() -> {
            if (!tryNative(() -> nativecodes.startapp(name))) {
                launchApplicationFallback(name);
            }
        });
    }

    private volatile String lastProcesses = "";
    private volatile long lastProcessesAt = 0;

    @Override
    public void refreshMemory() {
        // nothing to do: "ps" already reports memory as a percentage of total RAM
    }

    @Override
    public synchronized String processes() {
        if (nativeUsable()) {
            try {
                String list = nativecodes.process();
                return list == null ? "" : list;
            } catch (Throwable t) {
                System.out.println("Caster: native process list failed, using ps: " + t);
                nativeFailed = true;
            }
        }
        long now = System.currentTimeMillis();
        if (now - lastProcessesAt < PROCESS_REFRESH_MS) {
            return lastProcesses;
        }
        lastProcessesAt = now;
        String out = Cmd.output("ps", "-axo", "pid=,ppid=,pcpu=,pmem=,comm=");
        if (out != null) {
            lastProcesses = parseProcesses(out, ProcessHandle.current().pid(), hidesKernelThreads());
        }
        return lastProcesses;
    }

    /** Linux lists kernel threads (children of pid 2) as processes; the task manager should not. */
    boolean hidesKernelThreads() {
        return false;
    }

    /**
     * Converts {@code ps -axo pid=,ppid=,pcpu=,pmem=,comm=} output into the lines the phone expects:
     * {@code "<pid> <cpu%> <ram%> <name>"} with whole-number percentages (the phone casts them to int and
     * the list is only re-sent to the phone when it changes, so decimals would make it change constantly).
     */
    static String parseProcesses(String psOutput, long ownPid, boolean hideKernelThreads) {
        List<String> lines = new ArrayList<>();
        for (String raw : psOutput.split("\n")) {
            String[] f = raw.trim().split("\\s+", 5);
            if (f.length < 5) {
                continue;
            }
            try {
                long pid = Long.parseLong(f[0]);
                long ppid = Long.parseLong(f[1]);
                // "0,5" with a decimal comma if the user's LC_ALL overrides our LC_NUMERIC=C
                long cpu = Math.round(Double.parseDouble(f[2].replace(',', '.')));
                long mem = Math.round(Double.parseDouble(f[3].replace(',', '.')));
                if (pid == ownPid || pid <= 0 || (hideKernelThreads && (pid == 2 || ppid == 2))) {
                    continue;
                }
                String name = baseName(f[4]);
                if (name.isEmpty() || name.equals("ps")) {
                    continue; // our own "ps" call
                }
                lines.add(pid + " " + cpu + " " + mem + " " + name);
            } catch (NumberFormatException e) {
                // header line or garbage: skip
            }
        }
        return String.join("\n", lines);
    }

    /** macOS prints the full executable path (which may contain spaces); keep only the file name. */
    static String baseName(String command) {
        String c = command.trim();
        int slash = c.lastIndexOf('/');
        return slash >= 0 ? c.substring(slash + 1) : c;
    }

    @Override
    public void killProcess(String pid) {
        if (pid == null || !pid.matches("[0-9]{1,10}")) {
            return;
        }
        long value = Long.parseLong(pid);
        if (value <= 1 || value == ProcessHandle.current().pid()) {
            return; // never init/launchd and never ourselves
        }
        if (tryNative(() -> nativecodes.Killprocess(pid))) {
            return;
        }
        ProcessHandle.of(value).ifPresent(handle -> {
            if (!handle.destroyForcibly()) {
                System.out.println("Caster: could not kill process " + pid + " (not allowed or already gone)");
            }
        });
    }
}
