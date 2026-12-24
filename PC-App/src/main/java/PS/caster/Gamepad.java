package PS.caster;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.HashSet;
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
 * <p>Each game layout on the phone has a name, and the phone tells this class which one is open. A game can have its
 * own keys: {@code gamepadProfiles} in {@code caster.json}, e.g. {@code {"Racing": {"cross": "SPACE", "r2": "UP"}}},
 * is applied on top of {@code gamepadKeys} while the layout of that name (case does not matter) is open.
 *
 * <p>Defaults (change them in {@code caster.json}, key {@code gamepadKeys}, e.g. {@code {"cross": "ENTER"}}):
 * D-pad = arrow keys, left stick = W A S D, right stick = mouse, cross = Space, circle = E, square = R,
 * triangle = F, L1 = Shift, L2 = right mouse button, R1 = Q, R2 = left mouse button, select = Tab, start = Esc.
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
            L1 = 1 << 8, L2 = 1 << 9, R1 = 1 << 10, R2 = 1 << 11, SELECT = 1 << 12, START = 1 << 13;
    private static final int BUTTON_COUNT = 14;
    private static final int BUTTON_MASK = (1 << BUTTON_COUNT) - 1;

    /** The names used in the settings file, in bit order, then the four directions of the left stick. */
    private static final String[] NAMES = {"up", "down", "left", "right", "triangle", "cross", "square", "circle",
            "l1", "l2", "r1", "r2", "select", "start", "lstickup", "lstickdown", "lstickleft", "lstickright"};
    private static final int STICK_UP = BUTTON_COUNT, STICK_DOWN = BUTTON_COUNT + 1,
            STICK_LEFT = BUTTON_COUNT + 2, STICK_RIGHT = BUTTON_COUNT + 3;

    /** Codes at or above this are mouse buttons ({@code MOUSE + 1} = left, 2 = right, 3 = middle). */
    static final int MOUSE = 0x10000;

    static final long TIMEOUT_MS = 500;
    /** Stick position (of 127) from which the left stick presses its key. */
    static final int STICK_PRESS = 40;
    private static final int MOUSE_DEADZONE = 14;
    private static final double MOUSE_SPEED = 20; // pixels per tick at full deflection
    private static final long TICK_MS = 16;
    /** After this long without packets a counter that went back to a small number is a new session, not a stale packet. */
    private static final long NEW_SESSION_MS = 1000;

    private static final int[] DEFAULTS = {
            KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT,
            KeyEvent.VK_F, KeyEvent.VK_SPACE, KeyEvent.VK_R, KeyEvent.VK_E,
            KeyEvent.VK_SHIFT, MOUSE + 2, KeyEvent.VK_Q, MOUSE + 1, KeyEvent.VK_TAB, KeyEvent.VK_ESCAPE,
            KeyEvent.VK_W, KeyEvent.VK_S, KeyEvent.VK_A, KeyEvent.VK_D};

    private final Output out;
    private final int[] codes = DEFAULTS.clone();
    private final Map<String, String> base;
    private final Map<String, Map<String, String>> profiles;
    private final Set<Integer> held = new HashSet<>();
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
        this.base = overrides == null ? Map.of() : overrides;
        this.profiles = profiles == null ? Map.of() : profiles;
        base.forEach((name, key) -> override(codes, name, key));
        timer = timed ? Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Caster gamepad");
            t.setDaemon(true);
            return t;
        }) : null;
    }

    private static void override(int[] codes, String name, String key) {
        if (name == null || key == null) {
            return;
        }
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(n)) {
                int code = codeFor(key);
                if (code > 0) {
                    codes[i] = code;
                }
                return;
            }
        }
    }

    /**
     * The phone says which game layout is open. If that game has its own keys they replace the usual ones; if the
     * keys change, everything that is held is let go first (a key pressed under the old meaning must come up).
     */
    synchronized void useProfile(String name) {
        int[] next = DEFAULTS.clone();
        base.forEach((n, k) -> override(next, n, k));
        if (name != null) {
            String wanted = name.trim();
            for (Map.Entry<String, Map<String, String>> e : profiles.entrySet()) {
                if (e.getKey() != null && e.getKey().trim().equalsIgnoreCase(wanted) && e.getValue() != null) {
                    e.getValue().forEach((n, k) -> override(next, n, k));
                    break;
                }
            }
        }
        if (!java.util.Arrays.equals(next, codes)) {
            releaseAll();
            System.arraycopy(next, 0, codes, 0, codes.length);
        }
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

        Set<Integer> want = new HashSet<>();
        int b = buttons & BUTTON_MASK;
        for (int i = 0; i < BUTTON_COUNT; i++) {
            if ((b & (1 << i)) != 0) {
                want.add(codes[i]);
            }
        }
        lx = clamp(lx);
        ly = clamp(ly);
        if (ly <= -STICK_PRESS) want.add(codes[STICK_UP]);
        if (ly >= STICK_PRESS) want.add(codes[STICK_DOWN]);
        if (lx <= -STICK_PRESS) want.add(codes[STICK_LEFT]);
        if (lx >= STICK_PRESS) want.add(codes[STICK_RIGHT]);

        for (Integer code : new HashSet<>(held)) {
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
            fracX += speed(mouseX);
            fracY += speed(mouseY);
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
        double a = Math.abs(axis) / 127.0;
        return Math.signum(axis) * Math.pow(a, 1.6) * MOUSE_SPEED;
    }

    /** Lets go of every key and button and stops the mouse. Safe to call at any time, also twice. */
    synchronized void releaseAll() {
        for (Integer code : new HashSet<>(held)) {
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

    /** The settings-file names, for the README and the tests. */
    static Map<String, Integer> defaults() {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < NAMES.length; i++) {
            m.put(NAMES[i], DEFAULTS[i]);
        }
        return m;
    }
}
