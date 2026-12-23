package PS.caster;

import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyTyperTest {
    private static String typed(char c) {
        List<String> log = new ArrayList<>();
        boolean ok = KeyTyper.type(c, new KeyTyper.Keys() {
            public void press(int k) { log.add("P" + k); }
            public void release(int k) { log.add("R" + k); }
            public void pause() { }
        });
        return ok ? String.join(" ", log) : null;
    }

    @Test
    void lowerCaseIsTheBareKey() {
        assertEquals("P65 R65", typed('a'));
        assertEquals("P" + KeyEvent.VK_SPACE + " R" + KeyEvent.VK_SPACE, typed(' '));
    }

    @Test
    void capitalsAndShiftedSymbolsHoldShift() {
        assertEquals("P16 P65 R65 R16", typed('A'));
        assertEquals("P16 P49 R49 R16", typed('!'));
        assertEquals("P16 P222 R222 R16", typed('"'));
        assertEquals("P16 P48 R48 R16", typed(')'));
        assertEquals("P16 P192 R192 R16", typed('~'));
    }

    @Test
    void everyPrintableAsciiCharacterCanBeTyped() {
        for (char c = 0x20; c <= 0x7E; c++) {
            assertTrue(typed(c) != null, "char " + (int) c);
        }
    }

    @Test
    void otherCharactersAreLeftToThePasteRoute() {
        assertFalse(KeyTyper.type('\n', new KeyTyper.Keys() {
            public void press(int k) { throw new AssertionError(); }
            public void release(int k) { throw new AssertionError(); }
            public void pause() { }
        }));
        assertEquals(null, typed('é'));
    }
}
