package PS.caster;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;

/**
 * What this PC remembers about the paired Caster phone, in {@code ~/.pcoid/caster.json} on every OS
 * (not next to the program: that folder may be read-only, and this file holds the access key).
 *
 * <p>The key lets whoever has it control this PC's counterpart on the phone and the other way round, so it is
 * never logged or printed, and on Linux/macOS the file is private to the user (mode 600).
 */
public final class CasterSettings {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Random id of this PC, 32 letters/digits (the phone only accepts [A-Za-z0-9]). */
    public String clientId;
    public String phoneHost;
    public int phonePort = 8080;
    public String phoneName;
    /** The access key the phone gave us at pairing. Secret. */
    public String key;
    /** Whether the phone may run commands on this PC. Off until the user switches it on here. */
    public volatile boolean allowCommands;
    /** Which webcam the phone sees when it asks for the camera (0 = first). */
    public int cameraIndex;
    /**
     * Optional key choices for the phone's game controller, e.g. {@code {"cross": "ENTER", "r2": "MOUSE1"}};
     * see {@link Gamepad} for the names and the defaults.
     */
    public java.util.Map<String, String> gamepadKeys;
    /** Keys for one game, used while the phone's layout of that name is open: {@code {"Racing": {"cross": "SPACE"}}}. */
    public java.util.Map<String, java.util.Map<String, String>> gamepadProfiles;
    /** Speed of the mouse that the controller's right stick moves (pixels per step; 0 = the default). */
    public int gamepadMouseSpeed;
    /** How the Gamepad page names the buttons: generic, xbox, playstation or nintendo. */
    public String gamepadStyle = "generic";
    /** The window's colour theme (dark by default, like the phone app). */
    public volatile boolean darkTheme = true;

    public boolean isPaired() {
        return key != null && !key.isBlank() && phoneHost != null && !phoneHost.isBlank();
    }

    /** Forgets the phone and its key (keeps this PC's id and the user's other choices). */
    public void unpair() {
        key = null;
        phoneHost = null;
        phoneName = null;
    }

    static Path file() {
        String dir = System.getProperty("pcoid.caster.dir");
        Path base = dir != null && !dir.isBlank() ? Paths.get(dir) : Paths.get(System.getProperty("user.home"), ".pcoid");
        return base.resolve("caster.json");
    }

    public static synchronized CasterSettings load() {
        CasterSettings s = null;
        try {
            Path f = file();
            if (Files.isRegularFile(f)) {
                s = GSON.fromJson(new String(Files.readAllBytes(f), StandardCharsets.UTF_8), CasterSettings.class);
            }
        } catch (Exception e) {
            System.out.println("Caster: cannot read the settings file, starting fresh: " + e.getClass().getSimpleName());
        }
        if (s == null) {
            s = new CasterSettings();
        }
        if (s.clientId == null || !s.clientId.matches("[A-Za-z0-9]{8,40}")) {
            s.clientId = newId();
        }
        if (s.phonePort < 1 || s.phonePort > 65535) {
            s.phonePort = 8080;
        }
        return s;
    }

    public synchronized void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("caster.json.tmp");
            Files.write(tmp, GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
            try {
                Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException | IOException ignored) {
                // Windows: the user profile folder is already private to the user
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.out.println("Caster: cannot save the settings file: " + e.getClass().getSimpleName());
        }
    }

    static String newId() {
        String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < 32; i++) {
            sb.append(alphabet.charAt(r.nextInt(alphabet.length())));
        }
        return sb.toString();
    }
}
