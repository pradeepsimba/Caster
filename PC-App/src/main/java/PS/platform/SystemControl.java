package PS.platform;

/**
 * Everything Caster asks the host operating system to do on behalf of the phone: power, volume, media keys,
 * brightness, screen blanking, the application list and the task manager.
 *
 * <p>Implementations never throw and never make the caller wait: a missing tool or an unsupported action is
 * logged and ignored, and on Linux/macOS the (slow) command line tools run on a background thread. The caller
 * is the loop that reads touchpad and keyboard events from the phone, which must not stall.
 */
public interface SystemControl {

    /** The implementation for the OS this JVM is running on. */
    static SystemControl get() {
        return Holder.INSTANCE;
    }

    void shutdown();

    void restart();

    void sleep();

    void lock();

    void blankScreen();

    void volumeUp();

    void volumeDown();

    void volumeMute();

    void mediaPrevious();

    /**
     * Presses a shortcut that uses the Super (Windows) key, written like {@code super+d}. False if this system has no
     * way of its own to do it, so the caller presses the keys itself.
     */
    default boolean superShortcut(String combo) {
        return false;
    }

    void mediaPlayPause();

    void mediaNext();

    void brightnessUp();

    void brightnessDown();

    /** Names of the installed applications, one per line, sorted. Empty if unknown. */
    String applications();

    /**
     * Starts an installed application by the name {@link #applications()} listed for it. Anything else is ignored:
     * this never runs an arbitrary path or command line.
     */
    void launchApplication(String name);

    /** Refreshes the RAM total that the process list needs (only the Windows native code uses it). */
    void refreshMemory();

    /**
     * Running processes, one per line as {@code "<pid> <cpu%> <ram%> <name>"}: exactly what the phone's
     * task manager parses. May return the previous snapshot if called again within a few seconds.
     */
    String processes();

    /** Force-kills the process with this numeric PID. */
    void killProcess(String pid);

    final class Holder {
        private Holder() {}

        static final SystemControl INSTANCE = create(OperatingSystem.current());

        static SystemControl create(OperatingSystem os) {
            return switch (os) {
                case WINDOWS -> new WindowsSystemControl();
                case MAC -> new MacSystemControl();
                case LINUX -> new LinuxSystemControl();
                case OTHER -> new LinuxSystemControl(); // other Unix-likes: best effort with the same tools
            };
        }
    }
}
