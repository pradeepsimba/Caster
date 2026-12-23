package PS.platform;

import PS.remotecontrolpc.nativecodes;

/**
 * Windows: the psfe JNI library does everything: power, lock, blank screen, process and app lists, and the
 * volume / media / brightness keys ({@code nativecodes.keys}). If the library failed to load, the power actions
 * fall back to the stock Windows commands and the rest is skipped instead of crashing.
 */
final class WindowsSystemControl implements SystemControl {

    private interface NativeCall {
        void run() throws Throwable;
    }

    private static boolean tryNative(NativeCall call) {
        if (!nativecodes.isAvailable()) {
            return false;
        }
        try {
            call.run();
            return true;
        } catch (Throwable t) {
            System.out.println("Caster: native call failed: " + t);
            return false;
        }
    }

    /** Taps a key by name through psfe ("VolumeUp", "PauseSong", "BrightnessUp" ...) on the actions thread. */
    private static void key(String name) {
        Cmd.async(() -> tryNative(() -> nativecodes.keys(name)));
    }

    @Override
    public void shutdown() {
        if (!tryNative(nativecodes::shutdown)) {
            Cmd.spawn("shutdown", "-s", "-t", "0");
        }
    }

    @Override
    public void restart() {
        // the native call already issues the restart; a second "shutdown -r" would only fail
        // with "shutdown already in progress"
        if (!tryNative(nativecodes::restart)) {
            Cmd.spawn("shutdown", "-r", "-t", "0");
        }
    }

    @Override
    public void sleep() {
        Cmd.spawn("Rundll32.exe", "powrprof.dll,SetSuspendState", "0,0,0");
    }

    @Override
    public void lock() {
        if (!tryNative(nativecodes::lockdown)) {
            Cmd.spawn("Rundll32.exe", "user32.dll,LockWorkStation");
        }
    }

    @Override
    public void blankScreen() {
        tryNative(nativecodes::blankscreen);
    }

    @Override
    public void volumeUp() {
        key("VolumeUp");
    }

    @Override
    public void volumeDown() {
        key("VolumeDown");
    }

    @Override
    public void volumeMute() {
        key("VolumeMute");
    }

    @Override
    public void mediaPrevious() {
        key("PrevSong");
    }

    @Override
    public void mediaPlayPause() {
        key("PauseSong");
    }

    @Override
    public void mediaNext() {
        key("NextSong");
    }

    @Override
    public void brightnessUp() {
        key("BrightnessUp");
    }

    @Override
    public void brightnessDown() {
        key("BrightnessDown");
    }

    @Override
    public String applications() {
        if (!nativecodes.isAvailable()) {
            return "";
        }
        try {
            String apps = nativecodes.appname();
            return apps == null ? "" : apps;
        } catch (Throwable t) {
            System.out.println("Caster: cannot list applications: " + t);
            return "";
        }
    }

    @Override
    public void launchApplication(String name) {
        if (name == null || name.isBlank() || name.length() > 300) {
            return;
        }
        Cmd.async(() -> tryNative(() -> nativecodes.startapp(name)));
    }

    @Override
    public void refreshMemory() {
        tryNative(nativecodes::ram);
    }

    @Override
    public String processes() {
        if (!nativecodes.isAvailable()) {
            return "";
        }
        try {
            String list = nativecodes.process();
            return list == null ? "" : list;
        } catch (Throwable t) {
            System.out.println("Caster: cannot list processes: " + t);
            return "";
        }
    }

    @Override
    public void killProcess(String pid) {
        // the native code validates the PID again; this keeps garbage away from it
        if (pid != null && pid.matches("[0-9]{1,10}")) {
            tryNative(() -> nativecodes.Killprocess(pid));
        }
    }
}
