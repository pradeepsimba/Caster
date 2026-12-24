package PS.caster;

import java.awt.event.KeyEvent;

/** USB HID keyboard usage ids (what the phone sends in {@code k:mods,usage}) to Java virtual key codes. */
final class Hid {
    private Hid() {}

    /** Modifier bits of the phone's {@code k:} command. */
    static final int CTRL = 1, SHIFT = 2, ALT = 4, META = 8;

    /** The shortcut in xdotool's words ({@code ctrl+super+d}), or null for a key it is not needed for. */
    static String xdotoolCombo(int mods, int usage) {
        String key = null;
        if (usage >= 0x04 && usage <= 0x1D) {
            key = String.valueOf((char) ('a' + usage - 0x04));
        } else if (usage >= 0x1E && usage <= 0x27) {
            key = String.valueOf("1234567890".charAt(usage - 0x1E));
        } else if (usage >= 0x3A && usage <= 0x45) {
            key = "F" + (usage - 0x3A + 1);
        } else if (usage != 0) {
            key = switch (usage) {
                case 0x28 -> "Return";
                case 0x29 -> "Escape";
                case 0x2A -> "BackSpace";
                case 0x2B -> "Tab";
                case 0x2C -> "space";
                case 0x37 -> "period";
                case 0x4A -> "Home";
                case 0x4B -> "Page_Up";
                case 0x4C -> "Delete";
                case 0x4D -> "End";
                case 0x4E -> "Page_Down";
                case 0x4F -> "Right";
                case 0x50 -> "Left";
                case 0x51 -> "Down";
                case 0x52 -> "Up";
                default -> null;
            };
            if (key == null) {
                return null;
            }
        }
        StringBuilder combo = new StringBuilder();
        if ((mods & CTRL) != 0) {
            combo.append("ctrl+");
        }
        if ((mods & SHIFT) != 0) {
            combo.append("shift+");
        }
        if ((mods & ALT) != 0) {
            combo.append("alt+");
        }
        if ((mods & META) != 0) {
            combo.append("super+");
        }
        if (key != null) {
            return combo.append(key).toString();
        }
        return combo.isEmpty() ? null : combo.substring(0, combo.length() - 1); // modifiers alone
    }

    /** The {@link KeyEvent} VK_ code for a HID usage, or -1 if this key is not supported. */
    static int toVirtualKey(int usage) {
        if (usage >= 0x04 && usage <= 0x1D) {
            return KeyEvent.VK_A + (usage - 0x04);
        }
        if (usage >= 0x1E && usage <= 0x26) {
            return KeyEvent.VK_1 + (usage - 0x1E);
        }
        if (usage >= 0x3A && usage <= 0x45) {
            return KeyEvent.VK_F1 + (usage - 0x3A);
        }
        return switch (usage) {
            case 0x27 -> KeyEvent.VK_0;
            case 0x28 -> KeyEvent.VK_ENTER;
            case 0x29 -> KeyEvent.VK_ESCAPE;
            case 0x2A -> KeyEvent.VK_BACK_SPACE;
            case 0x2B -> KeyEvent.VK_TAB;
            case 0x2C -> KeyEvent.VK_SPACE;
            case 0x2D -> KeyEvent.VK_MINUS;
            case 0x2E -> KeyEvent.VK_EQUALS;
            case 0x2F -> KeyEvent.VK_OPEN_BRACKET;
            case 0x30 -> KeyEvent.VK_CLOSE_BRACKET;
            case 0x31 -> KeyEvent.VK_BACK_SLASH;
            case 0x33 -> KeyEvent.VK_SEMICOLON;
            case 0x34 -> KeyEvent.VK_QUOTE;
            case 0x35 -> KeyEvent.VK_BACK_QUOTE;
            case 0x36 -> KeyEvent.VK_COMMA;
            case 0x37 -> KeyEvent.VK_PERIOD;
            case 0x38 -> KeyEvent.VK_SLASH;
            case 0x39 -> KeyEvent.VK_CAPS_LOCK;
            case 0x46 -> KeyEvent.VK_PRINTSCREEN;
            case 0x47 -> KeyEvent.VK_SCROLL_LOCK;
            case 0x48 -> KeyEvent.VK_PAUSE;
            case 0x49 -> KeyEvent.VK_INSERT;
            case 0x4A -> KeyEvent.VK_HOME;
            case 0x4B -> KeyEvent.VK_PAGE_UP;
            case 0x4C -> KeyEvent.VK_DELETE;
            case 0x4D -> KeyEvent.VK_END;
            case 0x4E -> KeyEvent.VK_PAGE_DOWN;
            case 0x4F -> KeyEvent.VK_RIGHT;
            case 0x50 -> KeyEvent.VK_LEFT;
            case 0x51 -> KeyEvent.VK_DOWN;
            case 0x52 -> KeyEvent.VK_UP;
            case 0x65 -> KeyEvent.VK_CONTEXT_MENU;
            default -> -1;
        };
    }
}
