package PS.caster;

import java.awt.Robot;
import java.awt.event.KeyEvent;

/**
 * Types plain ASCII (letters, digits, punctuation, space) key by key on a US keyboard layout: capitals and the
 * shifted symbols are sent as Shift + key. Anything else is pasted by {@link InputExecutor} instead.
 */
final class KeyTyper {
    private KeyTyper() {}

    /** Where the key events go: a {@link Robot} for real, a recorder in the tests. */
    interface Keys {
        void press(int keyCode);

        void release(int keyCode);

        void pause();
    }

    // The US layout's punctuation keys, in the same order unshifted and shifted.
    private static final String PLAIN = "`-=[]\\;',./";
    private static final String SHIFTED = "~_+{}|:\"<>?";
    private static final int[] PUNCTUATION = {
            KeyEvent.VK_BACK_QUOTE, KeyEvent.VK_MINUS, KeyEvent.VK_EQUALS, KeyEvent.VK_OPEN_BRACKET,
            KeyEvent.VK_CLOSE_BRACKET, KeyEvent.VK_BACK_SLASH, KeyEvent.VK_SEMICOLON, KeyEvent.VK_QUOTE,
            KeyEvent.VK_COMMA, KeyEvent.VK_PERIOD, KeyEvent.VK_SLASH};
    private static final String SHIFTED_DIGITS = ")!@#$%^&*(";

    /** The key code for {@code c} and whether Shift is held with it, or null if it is not plain ASCII. */
    static int[] keyFor(char c) {
        if (c >= 'a' && c <= 'z') {
            return new int[]{KeyEvent.VK_A + (c - 'a'), 0};
        }
        if (c >= 'A' && c <= 'Z') {
            return new int[]{KeyEvent.VK_A + (c - 'A'), 1};
        }
        if (c >= '0' && c <= '9') {
            return new int[]{KeyEvent.VK_0 + (c - '0'), 0};
        }
        if (c == ' ') {
            return new int[]{KeyEvent.VK_SPACE, 0};
        }
        int i = SHIFTED_DIGITS.indexOf(c);
        if (i >= 0) {
            return new int[]{KeyEvent.VK_0 + i, 1};
        }
        i = PLAIN.indexOf(c);
        if (i >= 0) {
            return new int[]{PUNCTUATION[i], 0};
        }
        i = SHIFTED.indexOf(c);
        if (i >= 0) {
            return new int[]{PUNCTUATION[i], 1};
        }
        return null;
    }

    /** Types one character; returns false (and types nothing) if it is not plain ASCII. */
    static boolean type(char c, Keys keys) {
        int[] key = keyFor(c);
        if (key == null) {
            return false;
        }
        if (key[1] != 0) {
            keys.press(KeyEvent.VK_SHIFT);
        }
        keys.press(key[0]);
        keys.pause();
        keys.release(key[0]);
        if (key[1] != 0) {
            keys.release(KeyEvent.VK_SHIFT);
        }
        return true;
    }

    /** A {@link Keys} that drives the real keyboard through a Robot. */
    static Keys of(Robot robot) {
        return new Keys() {
            @Override
            public void press(int keyCode) {
                robot.keyPress(keyCode);
            }

            @Override
            public void release(int keyCode) {
                robot.keyRelease(keyCode);
            }

            @Override
            public void pause() {
                robot.delay(10);
            }
        };
    }
}
