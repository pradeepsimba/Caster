package PS.remotecontrolpc;

public class nativecodes {

    private static final boolean AVAILABLE = load();

    /**
     * psfe is the native helper library (see psfe/src/main/cpp/psfe.cpp): psfe.dll on Windows, libpsfe.so on Linux,
     * libpsfe.dylib on macOS. If it cannot be loaded the class must still initialise, otherwise every later use
     * would throw NoClassDefFoundError; callers check this flag first (PS.platform.SystemControl is the only user
     * of these native methods and falls back to command line tools).
     */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    private static boolean load() {
        boolean windows = PS.platform.OperatingSystem.current() == PS.platform.OperatingSystem.WINDOWS;
        try {
            loadByName(windows);
            return true;
        } catch (Throwable first) {
            // Started without -Djava.library.path (for example from an IDE): look where the build puts the library.
            for (java.io.File dir : candidateDirs()) {
                try {
                    if (loadFromDir(dir, windows)) {
                        return true;
                    }
                } catch (Throwable ignored) {
                    // try the next folder
                }
            }
            System.out.println("Caster: native library psfe not loaded, using fallbacks: " + first);
            return false;
        }
    }

    private static void loadByName(boolean windows) {
        if (windows) {
            // Newer JDKs don't look next to psfe.dll for its dependencies,
            // so load the Qt runtime first (all of them sit on java.library.path).
            // (The Linux/macOS build of psfe does not use Qt.)
            System.loadLibrary("Qt6Core");
            System.loadLibrary("Qt6Concurrent");
        }
        System.loadLibrary("psfe");
    }

    private static boolean loadFromDir(java.io.File dir, boolean windows) {
        java.io.File lib = new java.io.File(dir, System.mapLibraryName("psfe"));
        if (!lib.isFile()) {
            return false;
        }
        if (windows) {
            for (String qt : new String[]{"Qt6Core", "Qt6Concurrent"}) {
                java.io.File f = new java.io.File(dir, System.mapLibraryName(qt));
                if (f.isFile()) {
                    System.load(f.getAbsolutePath());
                }
            }
        }
        System.load(lib.getAbsolutePath());
        return true;
    }

    /** Folders that can hold the library: the build output next to the project, and the app image's own folders. */
    private static java.util.List<java.io.File> candidateDirs() {
        java.util.List<java.io.File> dirs = new java.util.ArrayList<>();
        String appDir = System.getProperty("jpackage.app-path");
        java.io.File cwd = new java.io.File(System.getProperty("user.dir", "."));
        dirs.add(new java.io.File(cwd, "psfe/build/native"));
        dirs.add(new java.io.File(cwd, "Javafx/psfe/build/native"));
        dirs.add(cwd);
        try {
            java.io.File code = new java.io.File(nativecodes.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            java.io.File base = code.isFile() ? code.getParentFile() : code; // jar folder, or build/classes/java/main
            dirs.add(base);
            for (java.io.File up = base; up != null; up = up.getParentFile()) {
                java.io.File project = new java.io.File(up, "psfe/build/native");
                if (project.isDirectory()) {
                    dirs.add(project);
                    break;
                }
            }
        } catch (Exception ignored) {
            // no code source: skip
        }
        if (appDir != null) {
            java.io.File parent = new java.io.File(appDir).getParentFile();
            if (parent != null) {
                dirs.add(new java.io.File(parent, "app"));
            }
        }
        return dirs;
    }

    // just call

    public static native void shutdown();

    public static native void restart();

    public static native void logout();

    public static native void sleeppc();

    public static native void lockdown();

    public static native void blankscreen();

    //get string

    public static native String appname();

    public static native String cpu();

    public static native String ram();

    public static native String process();

   //send string

    public static native void Killprocess(String name);

    public static native void startapp(String name);

    public static native void keys(String name);

}