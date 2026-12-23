package PS.caster;

import PS.mousekeyboardcontrol.MouseKeyboardControl;
import PS.platform.OperatingSystem;
import PS.platform.SystemControl;

import java.awt.GraphicsEnvironment;
import java.awt.MouseInfo;
import java.awt.PointerInfo;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Carries out what the phone sends: mouse, keyboard, media keys, text and system actions.
 *
 * <p>The phone's command strings are {@code head:argument}; the head is matched exactly after splitting at the
 * first colon. Anything unknown or malformed is ignored (one bad command must never stop the stream).
 */
final class InputExecutor implements UdpInputServer.Pointer {

    private final Object lock = new Object();
    private final Robot robot;
    private final SystemControl system = SystemControl.get();
    private final CasterTools tools;
    private final boolean mac = OperatingSystem.current() == OperatingSystem.MAC;

    InputExecutor(CasterTools tools) {
        this.tools = tools;
        Robot r = null;
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                r = new Robot();
                r.setAutoDelay(0);
            } catch (Exception | Error e) {
                System.out.println("Caster: keyboard/mouse control is not available here: " + e);
            }
        }
        this.robot = r;
    }

    boolean hasRobot() {
        return robot != null;
    }

    /** Runs one command string; never throws. */
    void execute(String cmd) {
        if (cmd == null) {
            return;
        }
        try {
            int colon = cmd.indexOf(':');
            if (colon <= 0) {
                return;
            }
            String head = cmd.substring(0, colon);
            String arg = cmd.substring(colon + 1);
            switch (head) {
                case "m" -> {
                    int comma = arg.indexOf(',');
                    move(Integer.parseInt(arg.substring(0, comma).trim()), Integer.parseInt(arg.substring(comma + 1).trim()));
                }
                case "c" -> click(Integer.parseInt(arg.trim()));
                case "md" -> button(Integer.parseInt(arg.trim()), true);
                case "mu" -> button(Integer.parseInt(arg.trim()), false);
                case "s" -> scroll(Integer.parseInt(arg.trim()));
                case "sh" -> scrollHorizontal(Integer.parseInt(arg.trim()));
                case "k" -> {
                    int comma = arg.indexOf(',');
                    key(Integer.parseInt(arg.substring(0, comma).trim()), Integer.parseInt(arg.substring(comma + 1).trim()));
                }
                case "mk" -> mediaKey(Integer.parseInt(arg.trim()));
                case "t" -> type(arg);
                case "sys" -> systemAction(arg.trim());
                case "url" -> tools.openUrl(arg.trim());
                case "app" -> tools.launchApplication(arg);
                case "kill" -> tools.killProcess(arg.trim());
                case "run" -> tools.runCommand(arg);
                default -> { }
            }
        } catch (RuntimeException e) {
            System.out.println("Caster: ignored a bad command (" + e.getClass().getSimpleName() + ")");
        }
    }

    // ---- mouse ----

    @Override
    public void move(int dx, int dy) {
        if (robot == null || (dx == 0 && dy == 0)) {
            return;
        }
        synchronized (lock) {
            PointerInfo info = MouseInfo.getPointerInfo();
            if (info == null) {
                return;
            }
            java.awt.Point p = info.getLocation();
            robot.mouseMove(p.x + dx, p.y + dy);
        }
    }

    private static int buttonMask(int button) {
        return switch (button) {
            case 1 -> InputEvent.BUTTON1_DOWN_MASK;
            case 2 -> InputEvent.BUTTON3_DOWN_MASK; // phone: 2 = right
            case 3 -> InputEvent.BUTTON2_DOWN_MASK; // phone: 3 = middle
            default -> 0;
        };
    }

    @Override
    public void click(int button) {
        int mask = buttonMask(button);
        if (robot == null || mask == 0) {
            return;
        }
        synchronized (lock) {
            robot.mousePress(mask);
            robot.mouseRelease(mask);
        }
    }

    @Override
    public void button(int button, boolean down) {
        int mask = buttonMask(button);
        if (robot == null || mask == 0) {
            return;
        }
        synchronized (lock) {
            if (down) {
                robot.mousePress(mask);
            } else {
                robot.mouseRelease(mask);
            }
        }
    }

    /** Phone: positive = wheel up (away from the user). Robot: positive = down. */
    @Override
    public void scroll(int wheel) {
        if (robot == null || wheel == 0) {
            return;
        }
        synchronized (lock) {
            robot.mouseWheel(-Math.max(-50, Math.min(50, wheel)));
        }
    }

    /** Robot has no horizontal wheel: Shift + wheel scrolls sideways in nearly every application. */
    void scrollHorizontal(int wheelH) {
        if (robot == null || wheelH == 0) {
            return;
        }
        synchronized (lock) {
            robot.keyPress(KeyEvent.VK_SHIFT);
            try {
                robot.mouseWheel(Math.max(-50, Math.min(50, wheelH)));
            } finally {
                robot.keyRelease(KeyEvent.VK_SHIFT);
            }
        }
    }

    // ---- keyboard ----

    private int metaKey() {
        return mac ? KeyEvent.VK_META : KeyEvent.VK_WINDOWS;
    }

    /** The virtual keys for the phone's modifier bit mask, in press order. */
    List<Integer> modifierKeys(int mods) {
        List<Integer> keys = new ArrayList<>(4);
        if ((mods & Hid.CTRL) != 0) {
            keys.add(KeyEvent.VK_CONTROL);
        }
        if ((mods & Hid.SHIFT) != 0) {
            keys.add(KeyEvent.VK_SHIFT);
        }
        if ((mods & Hid.ALT) != 0) {
            keys.add(KeyEvent.VK_ALT);
        }
        if ((mods & Hid.META) != 0) {
            keys.add(metaKey());
        }
        return keys;
    }

    /** Presses the modifiers, taps the key, releases in reverse order. {@code usage == 0} taps the modifiers alone. */
    void key(int mods, int usage) {
        if (robot == null) {
            return;
        }
        int vk = usage == 0 ? -1 : Hid.toVirtualKey(usage);
        if (usage != 0 && vk < 0) {
            return;
        }
        List<Integer> mk = modifierKeys(mods);
        if (vk < 0 && mk.isEmpty()) {
            return;
        }
        synchronized (lock) {
            int pressed = 0;
            try {
                for (int m : mk) {
                    robot.keyPress(m);
                    pressed++;
                }
                if (vk >= 0) {
                    robot.keyPress(vk);
                    robot.keyRelease(vk);
                }
            } finally {
                for (int i = pressed - 1; i >= 0; i--) {
                    robot.keyRelease(mk.get(i));
                }
            }
        }
    }

    void mediaKey(int usage16) {
        switch (usage16) {
            case 0xCD -> system.mediaPlayPause();
            case 0xB5 -> system.mediaNext();
            case 0xB6 -> system.mediaPrevious();
            case 0xE9 -> system.volumeUp();
            case 0xEA -> system.volumeDown();
            case 0xE2 -> system.volumeMute();
            default -> { }
        }
    }

    /** Plain ASCII is typed key by key; anything else goes through the clipboard (Robot cannot type it). */
    void type(String text) {
        if (robot == null || text == null || text.isEmpty()) {
            return;
        }
        if (text.length() > 4000) {
            text = text.substring(0, 4000);
        }
        boolean ascii = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x20 || c > 0x7E) {
                ascii = false;
                break;
            }
        }
        if (ascii) {
            MouseKeyboardControl keyboard = keyboard();
            synchronized (lock) {
                for (int i = 0; i < text.length(); i++) {
                    keyboard.typeCharacter(text.charAt(i));
                }
            }
        } else {
            pasteText(text);
        }
    }

    private MouseKeyboardControl keyboardInstance;

    private synchronized MouseKeyboardControl keyboard() {
        if (keyboardInstance == null) {
            keyboardInstance = new MouseKeyboardControl();
        }
        return keyboardInstance;
    }

    private void pasteText(String text) {
        synchronized (lock) {
            var clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            Object previous = null;
            try {
                if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                    previous = clipboard.getData(DataFlavor.stringFlavor);
                }
            } catch (Exception ignored) {
                // clipboard busy or not text: nothing to restore
            }
            try {
                clipboard.setContents(new StringSelection(text), null);
                int paste = mac ? KeyEvent.VK_META : KeyEvent.VK_CONTROL;
                robot.keyPress(paste);
                robot.keyPress(KeyEvent.VK_V);
                robot.keyRelease(KeyEvent.VK_V);
                robot.keyRelease(paste);
                robot.delay(120); // let the target application read the clipboard before it is put back
            } finally {
                if (previous instanceof String s) {
                    try {
                        clipboard.setContents(new StringSelection(s), null);
                    } catch (Exception ignored) {
                        // leave the pasted text there
                    }
                }
            }
        }
    }

    // ---- system ----

    void systemAction(String action) {
        switch (action) {
            case "lock" -> system.lock();
            case "sleep" -> system.sleep();
            case "shutdown" -> system.shutdown();
            case "restart" -> system.restart();
            case "mute" -> system.volumeMute();
            case "brightness_up" -> system.brightnessUp();
            case "brightness_down" -> system.brightnessDown();
            case "blank" -> system.blankScreen();
            case "alt_tab" -> key(Hid.ALT, 0x2B);
            default -> { }
        }
    }
}
