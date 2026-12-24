package PS.platform;

import PS.remotecontrolpc.nativecodes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.TreeMap;

/**
 * Linux (and other Unix-likes): standard command line tools, no root needed in a normal desktop session.
 * Each action lists the usual tools in order of preference and uses the first one that is installed.
 * Screen blanking and the Ctrl+Alt+L fallback work on X11; on Wayland they depend on the compositor.
 */
final class LinuxSystemControl extends UnixSystemControl {

    private static final int VOLUME_STEP_PERCENT = 5;
    private static final int BRIGHTNESS_STEP_PERCENT = 10;

    @Override
    boolean hidesKernelThreads() {
        return true;
    }

    /** Java's Robot has no key for Super on Linux (it silently presses nothing), so xdotool does these. */
    @Override
    public boolean superShortcut(String combo) {
        if (Cmd.runOk("xdotool", "key", combo)) {
            return true;
        }
        System.out.println("Caster: install xdotool for shortcuts that use the Super key (sudo apt install xdotool)");
        return false;
    }

    private static final java.util.regex.Pattern PLAYER =
            java.util.regex.Pattern.compile("org\\.mpris\\.MediaPlayer2\\.[A-Za-z0-9_.-]+");

    /**
     * Talks to the media player itself (MPRIS over D-Bus), which works on Wayland where faked media keys often do
     * not: the one that is playing, else the first. False if no player is running or it did not answer.
     */
    private static boolean mpris(String method) {
        String names = Cmd.output("gdbus", "call", "--session", "--dest", "org.freedesktop.DBus",
                "--object-path", "/org/freedesktop/DBus", "--method", "org.freedesktop.DBus.ListNames");
        if (names == null) {
            return false;
        }
        String chosen = null;
        var found = PLAYER.matcher(names);
        while (found.find()) {
            String player = found.group();
            String status = Cmd.output("gdbus", "call", "--session", "--dest", player, "--object-path",
                    "/org/mpris/MediaPlayer2", "--method", "org.freedesktop.DBus.Properties.Get",
                    "org.mpris.MediaPlayer2.Player", "PlaybackStatus");
            if (status != null && status.contains("Playing")) {
                chosen = player;
                break;
            }
            if (chosen == null) {
                chosen = player;
            }
        }
        return chosen != null && Cmd.runOk("gdbus", "call", "--session", "--dest", chosen, "--object-path",
                "/org/mpris/MediaPlayer2", "--method", "org.mpris.MediaPlayer2.Player." + method);
    }

    @Override
    public void shutdown() {
        async(() -> {
            if (tryNative(nativecodes::shutdown)) {
                return; // libpsfe did it
            }
            Cmd.firstOk("shutdown",
                    Cmd.of("systemctl", "poweroff"),
                    Cmd.of("shutdown", "-h", "now"),
                    Cmd.of("loginctl", "poweroff"));
        });
    }

    @Override
    public void restart() {
        async(() -> {
            if (tryNative(nativecodes::restart)) {
                return; // libpsfe did it
            }
            Cmd.firstOk("restart",
                    Cmd.of("systemctl", "reboot"),
                    Cmd.of("shutdown", "-r", "now"),
                    Cmd.of("loginctl", "reboot"));
        });
    }

    @Override
    public void sleep() {
        async(() -> {
            if (tryNative(nativecodes::sleeppc)) {
                return; // libpsfe did it
            }
            Cmd.firstOk("sleep",
                    Cmd.of("systemctl", "suspend"),
                    Cmd.of("loginctl", "suspend"),
                    Cmd.of("pm-suspend"));
        });
    }

    @Override
    public void lock() {
        async(() -> {
            if (tryNative(nativecodes::lockdown)) {
                return; // libpsfe did it
            }
            if (Cmd.firstOk("lock screen",
                    Cmd.of("loginctl", "lock-session"),
                    Cmd.of("xdg-screensaver", "lock"),
                    Cmd.of("gnome-screensaver-command", "--lock"),
                    Cmd.of("qdbus", "org.freedesktop.ScreenSaver", "/ScreenSaver", "Lock"),
                    Cmd.of("cinnamon-screensaver-command", "--lock"),
                    Cmd.of("mate-screensaver-command", "--lock"),
                    Cmd.of("xflock4"),
                    Cmd.of("i3lock"))) {
                return;
            }
            // No lock tool found. Most Linux desktops lock with Ctrl+Alt+L (X11 only).
            try {
                java.awt.Robot robot = new java.awt.Robot();
                robot.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
                robot.keyPress(java.awt.event.KeyEvent.VK_ALT);
                robot.keyPress(java.awt.event.KeyEvent.VK_L);
                robot.delay(10);
                robot.keyRelease(java.awt.event.KeyEvent.VK_L);
                robot.keyRelease(java.awt.event.KeyEvent.VK_ALT);
                robot.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
            } catch (Exception e) {
                System.out.println("Caster: cannot lock the screen: " + e);
            }
        });
    }

    @Override
    public void blankScreen() {
        async(() -> {
            if (tryNative(nativecodes::blankscreen)) {
                return; // libpsfe did it
            }
            // xset has no effect on Wayland; GNOME's screen saver blanks there and any input brings the picture back
            if (System.getenv("WAYLAND_DISPLAY") != null && Cmd.firstOk("blank screen",
                    Cmd.of("gdbus", "call", "--session", "--dest", "org.gnome.ScreenSaver", "--object-path",
                            "/org/gnome/ScreenSaver", "--method", "org.gnome.ScreenSaver.SetActive", "true"))) {
                return;
            }
            Cmd.firstOk("blank screen",
                    Cmd.of("xset", "dpms", "force", "off"),
                    Cmd.of("qdbus", "org.kde.kglobalaccel", "/component/org_kde_powerdevil",
                            "invokeShortcut", "Turn Off Screen"));
        });
    }

    @Override
    public void volumeUp() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeUp"))) {
                return; // libpsfe did it
            }
            Cmd.firstOk("volume up",
                    Cmd.of("pactl", "set-sink-volume", "@DEFAULT_SINK@", "+" + VOLUME_STEP_PERCENT + "%"),
                    Cmd.of("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", VOLUME_STEP_PERCENT + "%+"),
                    Cmd.of("amixer", "-D", "pulse", "sset", "Master", VOLUME_STEP_PERCENT + "%+"),
                    Cmd.of("amixer", "sset", "Master", VOLUME_STEP_PERCENT + "%+"));
        });
    }

    @Override
    public void volumeDown() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeDown"))) {
                return; // libpsfe did it
            }
            Cmd.firstOk("volume down",
                    Cmd.of("pactl", "set-sink-volume", "@DEFAULT_SINK@", "-" + VOLUME_STEP_PERCENT + "%"),
                    Cmd.of("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", VOLUME_STEP_PERCENT + "%-"),
                    Cmd.of("amixer", "-D", "pulse", "sset", "Master", VOLUME_STEP_PERCENT + "%-"),
                    Cmd.of("amixer", "sset", "Master", VOLUME_STEP_PERCENT + "%-"));
        });
    }

    @Override
    public void volumeMute() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("VolumeMute"))) {
                return; // libpsfe did it
            }
            Cmd.firstOk("mute",
                    Cmd.of("pactl", "set-sink-mute", "@DEFAULT_SINK@", "toggle"),
                    Cmd.of("wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", "toggle"),
                    Cmd.of("amixer", "-D", "pulse", "sset", "Master", "toggle"),
                    Cmd.of("amixer", "sset", "Master", "toggle"));
        });
    }

    @Override
    public void mediaPrevious() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("PrevSong"))) {
                return; // libpsfe did it
            }
            if (mpris("Previous")) {
                return;
            }
            Cmd.firstOk("previous track",
                    Cmd.of("playerctl", "previous"),
                    Cmd.of("xdotool", "key", "XF86AudioPrev"));
        });
    }

    @Override
    public void mediaPlayPause() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("PauseSong"))) {
                return; // libpsfe did it
            }
            if (mpris("PlayPause")) {
                return;
            }
            Cmd.firstOk("play/pause",
                    Cmd.of("playerctl", "play-pause"),
                    Cmd.of("xdotool", "key", "XF86AudioPlay"));
        });
    }

    @Override
    public void mediaNext() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("NextSong"))) {
                return; // libpsfe did it
            }
            if (mpris("Next")) {
                return;
            }
            Cmd.firstOk("next track",
                    Cmd.of("playerctl", "next"),
                    Cmd.of("xdotool", "key", "XF86AudioNext"));
        });
    }

    @Override
    public void brightnessUp() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("BrightnessUp"))) {
                return; // libpsfe did it
            }
            if (!Cmd.firstOk("brightness up",
                    Cmd.of("brightnessctl", "set", BRIGHTNESS_STEP_PERCENT + "%+"),
                    Cmd.of("light", "-A", String.valueOf(BRIGHTNESS_STEP_PERCENT)),
                    Cmd.of("xbacklight", "-inc", String.valueOf(BRIGHTNESS_STEP_PERCENT)))) {
                logindBrightness(BRIGHTNESS_STEP_PERCENT);
            }
        });
    }

    @Override
    public void brightnessDown() {
        async(() -> {
            if (tryNative(() -> nativecodes.keys("BrightnessDown"))) {
                return; // libpsfe did it
            }
            if (!Cmd.firstOk("brightness down",
                    Cmd.of("brightnessctl", "set", BRIGHTNESS_STEP_PERCENT + "%-"),
                    Cmd.of("light", "-U", String.valueOf(BRIGHTNESS_STEP_PERCENT)),
                    Cmd.of("xbacklight", "-dec", String.valueOf(BRIGHTNESS_STEP_PERCENT)))) {
                logindBrightness(-BRIGHTNESS_STEP_PERCENT);
            }
        });
    }

    /** Without a brightness tool: logind lets the signed-in user set the backlight directly. */
    private static void logindBrightness(int percent) {
        try (Stream<Path> devices = Files.list(Paths.get("/sys/class/backlight"))) {
            Path device = devices.findFirst().orElse(null);
            if (device == null) {
                return;
            }
            int max = Integer.parseInt(Files.readString(device.resolve("max_brightness")).trim());
            int now = Integer.parseInt(Files.readString(device.resolve("brightness")).trim());
            // never all the way to black
            int next = Math.max(Math.max(1, max / 100), Math.min(max, now + max * percent / 100));
            Cmd.firstOk("brightness", Cmd.of("busctl", "call", "org.freedesktop.login1",
                    "/org/freedesktop/login1/session/auto", "org.freedesktop.login1.Session", "SetBrightness", "ssu",
                    "backlight", device.getFileName().toString(), String.valueOf(next)));
        } catch (IOException | NumberFormatException e) {
            System.out.println("Caster: cannot change the brightness: " + e.getMessage());
        }
    }

    // ---- application list: the freedesktop .desktop launchers ----------------------------------

    @Override
    String applicationsFallback() {
        String home = System.getProperty("user.home", "");
        List<Path> dirs = List.of(
                Paths.get("/usr/share/applications"),
                Paths.get("/usr/local/share/applications"),
                Paths.get("/var/lib/flatpak/exports/share/applications"),
                Paths.get("/var/lib/snapd/desktop/applications"),
                Paths.get(home, ".local/share/applications"),
                Paths.get(home, ".local/share/flatpak/exports/share/applications"));
        // case-insensitive and de-duplicated: the same app is often installed system-wide and per user
        Map<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(dir, 2)) {
                files.filter(p -> p.getFileName().toString().endsWith(".desktop")).forEach(p -> {
                    try {
                        String name = desktopEntryName(new String(Files.readAllBytes(p), StandardCharsets.UTF_8));
                        if (name != null) {
                            names.putIfAbsent(name, name);
                        }
                    } catch (IOException e) {
                        // unreadable launcher: skip it
                    }
                });
            } catch (IOException | RuntimeException e) {
                System.out.println("Caster: cannot read " + dir + ": " + e.getMessage());
            }
        }
        return String.join("\n", names.values());
    }

    /**
     * The display name of a .desktop launcher, or null if it should not be listed (not an application,
     * hidden, or no name). Only the {@code [Desktop Entry]} group counts: later groups such as
     * {@code [Desktop Action ...]} have their own Name= lines.
     */
    static String desktopEntryName(String fileContent) {
        boolean inEntry = false;
        String name = null;
        for (String raw : fileContent.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("[")) {
                if (inEntry) {
                    break; // left the [Desktop Entry] group
                }
                inEntry = line.equals("[Desktop Entry]");
                continue;
            }
            if (!inEntry || line.startsWith("#")) {
                continue;
            }
            if (line.equals("NoDisplay=true") || line.equals("Hidden=true")) {
                return null;
            }
            if (line.startsWith("Type=") && !line.equals("Type=Application")) {
                return null;
            }
            if (line.startsWith("Name=") && name == null) { // "Name[de]=" is a different key
                name = line.substring("Name=".length()).trim();
            }
        }
        return name == null || name.isEmpty() ? null : name;
    }
}
