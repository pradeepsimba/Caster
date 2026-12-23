package PS.platform;

import PS.remotecontrolpc.nativecodes;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * macOS: {@code osascript} (AppleScript), {@code pmset} and the {@code .app} folders.
 *
 * <p>Limits: macOS has no command line for the hardware media keys or the display brightness, so brightness is
 * unsupported and the media keys only reach Music and Spotify (if running). The first AppleScript call that
 * controls "System Events" makes macOS ask the user for the Automation permission.
 */
final class MacSystemControl extends UnixSystemControl {

    private static final int VOLUME_STEP = 6; // out of 100: about one hardware key press (1/16)

    private static boolean osascript(String... lines) {
        List<String> cmd = new ArrayList<>();
        cmd.add("osascript");
        for (String line : lines) {
            cmd.add("-e");
            cmd.add(line);
        }
        return Cmd.runOk(cmd.toArray(new String[0]));
    }

    @Override
    public void shutdown() {
        async(() -> {
            if (tryNative(nativecodes::shutdown)) {
                return; // libpsfe did it
            }
            if (!osascript("tell application \"System Events\" to shut down")) {
                System.out.println("Caster: shutdown failed (the Automation permission for System Events may be missing)");
            }
        });
    }

    @Override
    public void restart() {
        async(() -> {
            if (tryNative(nativecodes::restart)) {
                return; // libpsfe did it
            }
            if (!osascript("tell application \"System Events\" to restart")) {
                System.out.println("Caster: restart failed (the Automation permission for System Events may be missing)");
            }
        });
    }

    @Override
    public void sleep() {
        async(() -> {
            if (tryNative(nativecodes::sleeppc)) {
                return; // libpsfe did it
            }
            Cmd.firstOk("sleep",
                    Cmd.of("pmset", "sleepnow"),
                    Cmd.of("osascript", "-e", "tell application \"System Events\" to sleep"));
        });
    }

    @Override
    public void lock() {
        async(() -> {
            if (tryNative(nativecodes::lockdown)) {
                return; // libpsfe did it
            }
            // Command line lock tool of older macOS versions; removed in macOS 11 and later
            String cgSession = "/System/Library/CoreServices/Menu Extras/User.menu/Contents/Resources/CGSession";
            if (new File(cgSession).canExecute() && Cmd.runOk(cgSession, "-suspend")) {
                return;
            }
            // Control+Command+Q is the macOS "Lock Screen" shortcut (needs the Accessibility permission)
            if (osascript("tell application \"System Events\" to keystroke \"q\" using {control down, command down}")) {
                return;
            }
            // last resort: turn the display off, which locks if "require password immediately" is set
            Cmd.runOk("pmset", "displaysleepnow");
        });
    }

    @Override
    void launchApplicationFallback(String name) {
        Cmd.firstOk("start application", Cmd.of("open", "-a", name));
    }

    @Override
    public void blankScreen() {
        async(() -> {
            if (tryNative(nativecodes::blankscreen)) {
                return; // libpsfe did it
            }
            Cmd.firstOk("blank screen", Cmd.of("pmset", "displaysleepnow"));
        });
    }

    @Override
    public void volumeUp() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeUp"))) {
                return; // libpsfe did it
            }
            osascript("set v to (output volume of (get volume settings)) + " + VOLUME_STEP,
                    "if v > 100 then set v to 100",
                    "set volume output volume v");
        });
    }

    @Override
    public void volumeDown() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeDown"))) {
                return; // libpsfe did it
            }
            osascript("set v to (output volume of (get volume settings)) - " + VOLUME_STEP,
                    "if v < 0 then set v to 0",
                    "set volume output volume v");
        });
    }

    @Override
    public void volumeMute() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeMute"))) {
                return; // libpsfe did it
            }
            osascript("set volume output muted (not (output muted of (get volume settings)))");
        });
    }

    @Override
    public void mediaPrevious() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("PrevSong"))) {
                return; // libpsfe did it
            }
            player("previous track");
        });
    }

    @Override
    public void mediaPlayPause() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("PauseSong"))) {
                return; // libpsfe did it
            }
            player("playpause");
        });
    }

    @Override
    public void mediaNext() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("NextSong"))) {
                return; // libpsfe did it
            }
            player("next track");
        });
    }

    /** Sends a command to Music and Spotify, but only to the ones that are running (never launches them). */
    private static void player(String command) {
        boolean any = false;
        for (String app : new String[]{"Music", "Spotify"}) {
            if (Cmd.runOk("pgrep", "-x", app)) {
                any |= osascript("tell application \"" + app + "\" to " + command);
            }
        }
        if (!any) {
            System.out.println("Caster: no running Music/Spotify to send '" + command + "' to");
        }
    }

    @Override
    public void brightnessUp() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("BrightnessUp"))) {
                return; // libpsfe did it
            }
            System.out.println("Caster: changing the brightness is not supported on macOS");
        });
    }

    @Override
    public void brightnessDown() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("BrightnessDown"))) {
                return; // libpsfe did it
            }
            System.out.println("Caster: changing the brightness is not supported on macOS");
        });
    }

    @Override
    String applicationsFallback() {
        String home = System.getProperty("user.home", "");
        List<Path> dirs = List.of(
                Paths.get("/Applications"),
                Paths.get("/Applications/Utilities"),
                Paths.get("/System/Applications"),
                Paths.get("/System/Applications/Utilities"),
                Paths.get(home, "Applications"));
        Map<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir, "*.app")) {
                for (Path app : entries) {
                    String file = app.getFileName().toString();
                    String name = file.substring(0, file.length() - ".app".length());
                    if (!name.isEmpty() && !name.startsWith("Uninstall ")) {
                        names.putIfAbsent(name, name);
                    }
                }
            } catch (IOException | RuntimeException e) {
                System.out.println("Caster: cannot read " + dir + ": " + e.getMessage());
            }
        }
        return String.join("\n", names.values());
    }
}
