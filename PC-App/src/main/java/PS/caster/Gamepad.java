package PS.caster;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The phone's game controller, turned into keyboard keys and mouse movement. There is no driver and nothing to
 * install: games that read the keyboard and mouse see a normal player.
 *
 * <p>The phone does not send "pressed" and "released" events. It sends the <b>whole state</b> (which buttons are
 * down and where the sticks are) many times a second, with a counter. A lost or late packet therefore costs nothing,
 * and a key can never stay stuck because a "released" message went missing: this class compares each new state with
 * the keys it holds and presses or releases the difference. If the packets stop (phone gone, Wi-Fi lost, app
 * closed) every key is released after {@link #TIMEOUT_MS}.
 *
 * <p>Every control presses one key or a combination such as {@code CTRL+C}. The keys are chosen on the "Gamepad"
 * page of the window and kept in {@code caster.json}: {@code gamepadKeys} for all games, and {@code gamepadProfiles}
 * for one game (the phone says which game layout is open, matched by name without regard to case). Defaults: D-pad =
 * arrow keys, left stick = W A S D, right stick = mouse, cross/A = Space, circle/B = E, square/X = R, triangle/Y = F,
 * L1 = Shift, L2 = right mouse button, R1 = Q, R2 = left mouse button, L3 = Ctrl, R3 = V, select = Tab, start = Esc.
 */
final class Gamepad {

    /** Receives the keys and mouse movement. {@code code} is a {@link KeyEvent} VK_ code or {@code MOUSE + button}. */
    interface Output {
        void key(int code, boolean down);

        void moveMouse(int dx, int dy);
    }

    // Bits of the button mask the phone sends (the same numbers are used by the Android app).
    static final int UP = 1, DOWN = 1 << 1, LEFT = 1 << 2, RIGHT = 1 << 3,
            TRIANGLE = 1 << 4, CROSS = 1 << 5, SQUARE = 1 << 6, CIRCLE = 1 << 7,
            L1 = 1 << 8, L2 = 1 << 9, R1 = 1 << 10, R2 = 1 << 11, SELECT = 1 << 12, START = 1 << 13,
            L3 = 1 << 14, R3 = 1 << 15;
    private static final int BUTTON_COUNT = 16;
    private static final int BUTTON_MASK = (1 << BUTTON_COUNT) - 1;

    /** The names used in the settings file, in bit order, then the four directions of the left stick. */
    private static final String[] NAMES = {"up", "down", "left", "right", "triangle", "cross", "square", "circle",
            "l1", "l2", "r1", "r2", "select", "start", "l3", "r3", "lstickup", "lstickdown", "lstickleft", "lstickright"};
    private static final int STICK_UP = BUTTON_COUNT, STICK_DOWN = BUTTON_COUNT + 1,
            STICK_LEFT = BUTTON_COUNT + 2, STICK_RIGHT = BUTTON_COUNT + 3;

    /** Codes at or above this are mouse buttons ({@code MOUSE + 1} = left, 2 = right, 3 = middle). */
    static final int MOUSE = 0x10000;

    static final long TIMEOUT_MS = 500;
    /** Stick position (of 127) from which the left stick presses its key. */
    static final int STICK_PRESS = 40;
    static final int DEFAULT_MOUSE_SPEED = 20;
    static final int MIN_MOUSE_SPEED = 4, MAX_MOUSE_SPEED = 60;
    private static final int MOUSE_DEADZONE = 14;
    private static final long TICK_MS = 16;
    /** After this long without packets a counter that went back to a small number is a new session, not a stale packet. */
    private static final long NEW_SESSION_MS = 1000;
    private static final int MAX_COMBO = 4;
    private static final int MAX_SEEN = 30;

    private static final int[] DEFAULTS = {
            KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT,
            KeyEvent.VK_F, KeyEvent.VK_SPACE, KeyEvent.VK_R, KeyEvent.VK_E,
            KeyEvent.VK_SHIFT, MOUSE + 2, KeyEvent.VK_Q, MOUSE + 1, KeyEvent.VK_TAB, KeyEvent.VK_ESCAPE,
            KeyEvent.VK_CONTROL, KeyEvent.VK_V,
            KeyEvent.VK_W, KeyEvent.VK_S, KeyEvent.VK_A, KeyEvent.VK_D};

    private final Output out;
    private int[][] codes = defaultCodes();
    private Map<String, String> base = Map.of();
    private Map<String, Map<String, String>> profiles = Map.of();
    private String profile; // the layout the phone has open
    private final Set<String> seen = new LinkedHashSet<>();
    private volatile double mouseSpeed = DEFAULT_MOUSE_SPEED;
    private final Set<Integer> held = new LinkedHashSet<>(); // in the order pressed, so a combination can be let go backwards
    private final ScheduledExecutorService timer;
    private ScheduledFuture<?> ticking;

    private boolean haveSeq;
    private int lastSeq;
    private long lastMs;
    private int mouseX, mouseY;
    private double fracX, fracY;

    /** {@code timed = false} (tests): nothing runs by itself, call {@link #tick} instead. */
    Gamepad(Output out, Map<String, String> overrides, boolean timed) {
        this(out, overrides, null, timed);
    }

    Gamepad(Output out, Map<String, String> overrides, Map<String, Map<String, String>> profiles, boolean timed) {
        this.out = out;
        configure(overrides, profiles, DEFAULT_MOUSE_SPEED);
        timer = timed ? Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Caster gamepad");
            t.setDaemon(true);
            return t;
        }) : null;
    }

    private static int[][] defaultCodes() {
        int[][] c = new int[DEFAULTS.length][];
        for (int i = 0; i < c.length; i++) {
            c[i] = new int[]{DEFAULTS[i]};
        }
        return c;
    }

    /**
     * Takes the user's choices ({@code gamepadKeys}, {@code gamepadProfiles}, mouse speed): they are copied, so the
     * caller may go on editing its maps and call this again. If the keys of the open game changed, whatever is held
     * is let go first.
     */
    synchronized void configure(Map<String, String> allGames, Map<String, Map<String, String>> perGame, int speed) {
        base = allGames == null ? Map.of() : new HashMap<>(allGames);
        Map<String, Map<String, String>> copy = new HashMap<>();
        if (perGame != null) {
            perGame.forEach((game, keys) -> {
                if (game != null && keys != null) {
                    copy.put(game, new HashMap<>(keys));
                }
            });
        }
        profiles = copy;
        mouseSpeed = speed >= MIN_MOUSE_SPEED && speed <= MAX_MOUSE_SPEED ? speed : DEFAULT_MOUSE_SPEED;
        rebuild();
    }

    private static void override(int[][] codes, String name, String keys) {
        if (name == null || keys == null) {
            return;
        }
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(n)) {
                int[] combo = codesFor(keys);
                if (combo != null) {
                    codes[i] = combo;
                }
                return;
            }
        }
    }

    /** Works out the keys for the open game; lets go of what is held if they differ from the ones in use. */
    private void rebuild() {
        int[][] next = defaultCodes();
        base.forEach((n, k) -> override(next, n, k));
        if (profile != null) {
            String wanted = profile.trim();
            for (Map.Entry<String, Map<String, String>> e : profiles.entrySet()) {
                if (e.getKey().trim().equalsIgnoreCase(wanted)) {
                    e.getValue().forEach((n, k) -> override(next, n, k));
                    break;
                }
            }
        }
        if (!Arrays.deepEquals(next, codes)) {
            releaseAll();
            codes = next;
        }
    }

    /**
     * The phone says which game layout is open. If that game has its own keys they replace the usual ones; if the
     * keys change, everything that is held is let go first (a key pressed under the old meaning must come up).
     */
    synchronized void useProfile(String name) {
        profile = name;
        if (name != null && !name.isBlank()) {
            seen.remove(name.trim());
            seen.add(name.trim());
            while (seen.size() > MAX_SEEN) {
                seen.remove(seen.iterator().next());
            }
        }
        rebuild();
    }

    /** The game layouts the phone has told this PC about (newest last), for the key page's list. */
    synchronized List<String> seenProfiles() {
        return new ArrayList<>(seen);
    }

    // ---- key names ----

    /** The names of the controls as written in the settings file, in the order of the key page. */
    static List<String> controlNames() {
        return List.of(NAMES);
    }

    /** The key text of a control when nothing is chosen for it (e.g. {@code "SPACE"}). */
    static String defaultText(String control) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(control)) {
                return text(new int[]{DEFAULTS[i]});
            }
        }
        return "";
    }

    /** {@code "CTRL+C"}, {@code "MOUSE1"}, ... for a combination of codes. */
    static String text(int[] combo) {
        List<String> parts = new ArrayList<>();
        for (int code : combo) {
            parts.add(nameOf(code));
        }
        return String.join("+", parts);
    }

    private static Map<Integer, String> keyNames;

    private static synchronized String nameOf(int code) {
        if (code >= MOUSE) {
            return "MOUSE" + (code - MOUSE);
        }
        if (keyNames == null) {
            Map<Integer, String> m = new HashMap<>();
            for (java.lang.reflect.Field f : KeyEvent.class.getFields()) {
                if (f.getName().startsWith("VK_") && f.getType() == int.class) {
                    try {
                        m.putIfAbsent(f.getInt(null), f.getName().substring(3));
                    } catch (IllegalAccessException ignored) {
                        // not readable: left out
                    }
                }
            }
            m.put(KeyEvent.VK_CONTROL, "CTRL");
            m.put(KeyEvent.VK_ESCAPE, "ESC");
            keyNames = m;
        }
        return keyNames.getOrDefault(code, "KEY" + code);
    }

    private static boolean isModifier(int code) {
        return code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_ALT
                || code == KeyEvent.VK_WINDOWS || code == KeyEvent.VK_META || code == KeyEvent.VK_ALT_GRAPH;
    }

    /** "SPACE", "ctrl", "A", "F5", "MOUSE1" ... to a code, or -1 if the name is not a known key. */
    static int codeFor(String name) {
        if (name == null) {
            return -1;
        }
        String n = name.trim().toUpperCase(Locale.ROOT);
        switch (n) {
            case "MOUSE1", "LEFTMOUSE", "MOUSELEFT" -> { return MOUSE + 1; }
            case "MOUSE2", "RIGHTMOUSE", "MOUSERIGHT" -> { return MOUSE + 2; }
            case "MOUSE3", "MIDDLEMOUSE", "MOUSEMIDDLE" -> { return MOUSE + 3; }
            case "ENTER", "RETURN" -> { return KeyEvent.VK_ENTER; }
            case "ESC", "ESCAPE" -> { return KeyEvent.VK_ESCAPE; }
            case "CTRL", "CONTROL" -> { return KeyEvent.VK_CONTROL; }
            case "BACKSPACE" -> { return KeyEvent.VK_BACK_SPACE; }
            case "DEL" -> { return KeyEvent.VK_DELETE; }
            case "WIN", "META", "SUPER" -> { return KeyEvent.VK_WINDOWS; }
            default -> { }
        }
        if (!n.matches("[A-Z0-9_]{1,20}")) {
            return -1;
        }
        try {
            java.lang.reflect.Field f = KeyEvent.class.getField("VK_" + n);
            return f.getType() == int.class ? f.getInt(null) : -1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    /**
     * One key or a combination ({@code "CTRL+SHIFT+M"}, at most {@value #MAX_COMBO} keys) to codes, or null if any
     * part is not a known key.
     */
    static int[] codesFor(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] parts = text.split("\\+", -1);
        if (parts.length > MAX_COMBO) {
            return null;
        }
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = codeFor(parts[i]);
            if (out[i] <= 0) {
                return null;
            }
        }
        // modifiers go down first, whatever order they were typed in ("C+CTRL" works like "CTRL+C")
        int[] sorted = new int[out.length];
        int n = 0;
        for (int c : out) {
            if (isModifier(c)) {
                sorted[n++] = c;
            }
        }
        for (int c : out) {
            if (!isModifier(c)) {
                sorted[n++] = c;
            }
        }
        return sorted;
    }

    // ---- the phone's states ----

    /**
     * Applies one state from the phone. Returns false if it was dropped as old (counters compare as 16-bit numbers
     * that wrap around, and a counter that restarts after a pause is accepted).
     */
    synchronized boolean apply(int seq, int buttons, int lx, int ly, int rx, int ry, long now) {
        seq &= 0xFFFF;
        if (haveSeq && now - lastMs <= NEW_SESSION_MS && (short) (seq - lastSeq) <= 0) {
            return false;
        }
        haveSeq = true;
        lastSeq = seq;
        lastMs = now;

        Set<Integer> want = new LinkedHashSet<>();
        int b = buttons & BUTTON_MASK;
        for (int i = 0; i < BUTTON_COUNT; i++) {
            if ((b & (1 << i)) != 0) {
                add(want, codes[i]);
            }
        }
        lx = clamp(lx);
        ly = clamp(ly);
        if (ly <= -STICK_PRESS) add(want, codes[STICK_UP]);
        if (ly >= STICK_PRESS) add(want, codes[STICK_DOWN]);
        if (lx <= -STICK_PRESS) add(want, codes[STICK_LEFT]);
        if (lx >= STICK_PRESS) add(want, codes[STICK_RIGHT]);

        // Keys that are no longer wanted come up newest first (the key before its modifiers); new ones go down in the
        // order of their combination (modifiers first).
        List<Integer> let = new ArrayList<>(held);
        Collections.reverse(let);
        for (Integer code : let) {
            if (!want.contains(code)) {
                held.remove(code);
                out.key(code, false);
            }
        }
        for (Integer code : want) {
            if (held.add(code)) {
                out.key(code, true);
            }
        }

        mouseX = Math.abs(clamp(rx)) < MOUSE_DEADZONE ? 0 : clamp(rx);
        mouseY = Math.abs(clamp(ry)) < MOUSE_DEADZONE ? 0 : clamp(ry);
        if (mouseX == 0 && mouseY == 0) {
            fracX = 0;
            fracY = 0;
        }
        updateTimer();
        return true;
    }

    private static void add(Set<Integer> want, int[] combo) {
        for (int code : combo) {
            want.add(code);
        }
    }

    private static int clamp(int v) {
        return Math.max(-127, Math.min(127, v));
    }

    /** One 16 ms step: moves the mouse by the right stick and releases everything if the phone went quiet. */
    synchronized void tick(long now) {
        if (held.isEmpty() && mouseX == 0 && mouseY == 0) {
            updateTimer();
            return;
        }
        if (now - lastMs > TIMEOUT_MS) {
            releaseAll();
            return;
        }
        if (mouseX != 0 || mouseY != 0) {
            fracX += speed(mouseX, mouseSpeed);
            fracY += speed(mouseY, mouseSpeed);
            int dx = (int) fracX;
            int dy = (int) fracY;
            fracX -= dx;
            fracY -= dy;
            if (dx != 0 || dy != 0) {
                out.moveMouse(dx, dy);
            }
        }
    }

    /** Pixels per step for a stick position: gentle near the middle, fast at the edge. */
    static double speed(int axis) {
        return speed(axis, DEFAULT_MOUSE_SPEED);
    }

    static double speed(int axis, double fullSpeed) {
        double a = Math.abs(axis) / 127.0;
        return Math.signum(axis) * Math.pow(a, 1.6) * fullSpeed;
    }

    /** Lets go of every key and button and stops the mouse. Safe to call at any time, also twice. */
    synchronized void releaseAll() {
        List<Integer> let = new ArrayList<>(held);
        Collections.reverse(let);
        for (Integer code : let) {
            out.key(code, false);
        }
        held.clear();
        mouseX = 0;
        mouseY = 0;
        fracX = 0;
        fracY = 0;
        haveSeq = false;
        updateTimer();
    }

    synchronized boolean isHolding() {
        return !held.isEmpty() || mouseX != 0 || mouseY != 0;
    }

    synchronized Set<Integer> heldCodes() {
        return new HashSet<>(held);
    }

    void shutdown() {
        releaseAll();
        if (timer != null) {
            timer.shutdownNow();
        }
    }

    /** The timer only runs while something is held or the mouse is moving. */
    private void updateTimer() {
        if (timer == null) {
            return;
        }
        boolean needed = !held.isEmpty() || mouseX != 0 || mouseY != 0;
        if (needed && ticking == null) {
            ticking = timer.scheduleAtFixedRate(() -> tick(System.currentTimeMillis()), TICK_MS, TICK_MS, TimeUnit.MILLISECONDS);
        } else if (!needed && ticking != null) {
            ticking.cancel(false);
            ticking = null;
        }
    }

    /** The default code of each control by its settings-file name (the first key of a combination). */
    static Map<String, Integer> defaults() {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < NAMES.length; i++) {
            m.put(NAMES[i], DEFAULTS[i]);
        }
        return m;
    }
}
