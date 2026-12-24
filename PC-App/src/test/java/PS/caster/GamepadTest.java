package PS.caster;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The phone's game controller: whole-state packets in, key presses/releases out. No Robot is used here. */
class GamepadTest {

    private final List<String> events = new ArrayList<>();
    private final List<int[]> moves = new ArrayList<>();
    private Gamepad pad;

    @BeforeEach
    void setUp() {
        pad = newPad(null);
    }

    private Gamepad newPad(Map<String, String> overrides) {
        return new Gamepad(new Gamepad.Output() {
            public void key(int code, boolean down) {
                events.add((down ? "+" : "-") + code);
            }

            public void moveMouse(int dx, int dy) {
                moves.add(new int[]{dx, dy});
            }
        }, overrides, false);
    }

    @Test
    void pressesAndReleasesOnlyTheDifference() {
        assertTrue(pad.apply(1, Gamepad.CROSS, 0, 0, 0, 0, 1000));
        assertEquals(List.of("+" + KeyEvent.VK_SPACE), events);

        // the same state again (a heartbeat) changes nothing
        assertTrue(pad.apply(2, Gamepad.CROSS, 0, 0, 0, 0, 1050));
        assertEquals(1, events.size());

        // cross stays down, circle joins
        pad.apply(3, Gamepad.CROSS | Gamepad.CIRCLE, 0, 0, 0, 0, 1100);
        assertEquals("+" + KeyEvent.VK_E, events.get(1));
        assertEquals(2, events.size());

        pad.apply(4, 0, 0, 0, 0, 0, 1150);
        assertEquals(4, events.size());
        assertTrue(events.contains("-" + KeyEvent.VK_SPACE));
        assertTrue(events.contains("-" + KeyEvent.VK_E));
        assertFalse(pad.isHolding());
    }

    @Test
    void theLeftStickPressesWasdWithADeadzone() {
        pad.apply(1, 0, 30, -30, 0, 0, 1000); // inside the dead zone
        assertTrue(events.isEmpty());

        pad.apply(2, 0, 100, -100, 0, 0, 1020); // right and up (up is negative y)
        assertEquals(Set.of(KeyEvent.VK_D, KeyEvent.VK_W), pad.heldCodes());

        pad.apply(3, 0, -100, 100, 0, 0, 1040); // left and down
        assertEquals(Set.of(KeyEvent.VK_A, KeyEvent.VK_S), pad.heldCodes());

        pad.apply(4, 0, 0, 0, 0, 0, 1060);
        assertTrue(pad.heldCodes().isEmpty());
    }

    @Test
    void theRightStickMovesTheMouseAtASpeedThatGrowsWithTheDeflection() {
        pad.apply(1, 0, 0, 0, 120, 0, 1000);
        pad.tick(1016);
        pad.tick(1032);
        assertFalse(moves.isEmpty());
        assertTrue(moves.stream().allMatch(m -> m[0] > 0 && m[1] == 0));

        assertTrue(Gamepad.speed(120) > Gamepad.speed(40));
        assertEquals(0, Gamepad.speed(0), 0.0);
        assertEquals(-Gamepad.speed(80), Gamepad.speed(-80), 1e-9);

        moves.clear();
        pad.apply(2, 0, 0, 0, 5, 5, 1040); // inside the dead zone: stops
        pad.tick(1056);
        assertTrue(moves.isEmpty());
    }

    @Test
    void oldAndDuplicatePacketsAreIgnoredButCountersMayWrapAround() {
        assertTrue(pad.apply(100, Gamepad.CROSS, 0, 0, 0, 0, 1000));
        assertFalse(pad.apply(100, 0, 0, 0, 0, 0, 1010), "duplicate");
        assertFalse(pad.apply(99, 0, 0, 0, 0, 0, 1020), "older");
        assertEquals(Set.of(KeyEvent.VK_SPACE), pad.heldCodes());


        Gamepad wrapping = newPad(null);
        assertTrue(wrapping.apply(0xFFFE, Gamepad.CROSS, 0, 0, 0, 0, 1030));
        assertTrue(wrapping.apply(0xFFFF, Gamepad.CROSS, 0, 0, 0, 0, 1035));
        assertTrue(wrapping.apply(0, Gamepad.CROSS | Gamepad.CIRCLE, 0, 0, 0, 0, 1040), "0 comes after 65535");
        assertTrue(wrapping.heldCodes().contains(KeyEvent.VK_E));
    }

    @Test
    void aCounterThatRestartsAfterAPauseIsANewSession() {
        pad.apply(5000, Gamepad.CROSS, 0, 0, 0, 0, 1000);
        // the phone left the screen and came back: its counter starts again from a small number
        assertTrue(pad.apply(1, Gamepad.CIRCLE, 0, 0, 0, 0, 5000));
        assertEquals(Set.of(KeyEvent.VK_E), pad.heldCodes());
    }

    @Test
    void everythingIsReleasedWhenThePacketsStop() {
        pad.apply(1, Gamepad.CROSS | Gamepad.R2, -100, 0, 90, 0, 1000);
        assertTrue(pad.isHolding());

        pad.tick(1300); // 300 ms of silence: still held
        assertTrue(pad.isHolding());

        events.clear();
        moves.clear();
        pad.tick(1000 + Gamepad.TIMEOUT_MS + 1);
        assertFalse(pad.isHolding());
        assertEquals(3, events.stream().filter(e -> e.startsWith("-")).count()); // space, left mouse, A
        assertTrue(events.contains("-" + (Gamepad.MOUSE + 1)));

        // and the mouse stays still afterwards
        pad.tick(2000);
        assertTrue(moves.isEmpty());
    }

    @Test
    void releaseAllIsSafeAndRepeatable() {
        pad.apply(1, Gamepad.L1 | Gamepad.START, 0, 0, 0, 0, 1000);
        pad.releaseAll();
        pad.releaseAll();
        assertEquals(2, events.stream().filter(e -> e.startsWith("-")).count());
        assertFalse(pad.isHolding());
    }

    @Test
    void mouseButtonsAndOverridesFromTheSettingsFile() {
        Gamepad custom = newPad(Map.of("cross", "enter", "r2", "mouse3", "bogus", "A", "square", "not-a-key"));
        custom.apply(1, Gamepad.CROSS | Gamepad.R2 | Gamepad.SQUARE, 0, 0, 0, 0, 1000);
        assertEquals(Set.of(KeyEvent.VK_ENTER, Gamepad.MOUSE + 3, KeyEvent.VK_R), custom.heldCodes()); // square keeps its default

        assertEquals(KeyEvent.VK_SPACE, Gamepad.codeFor(" space "));
        assertEquals(KeyEvent.VK_CONTROL, Gamepad.codeFor("ctrl"));
        assertEquals(KeyEvent.VK_F5, Gamepad.codeFor("F5"));
        assertEquals(KeyEvent.VK_5, Gamepad.codeFor("5"));
        assertEquals(Gamepad.MOUSE + 1, Gamepad.codeFor("MOUSE1"));
        assertEquals(-1, Gamepad.codeFor("nonsense"));
        assertEquals(-1, Gamepad.codeFor("A; rm -rf"));
        assertEquals(-1, Gamepad.codeFor(null));
    }

    @Test
    void aGameLayoutCanHaveItsOwnKeys() {
        Gamepad g = new Gamepad(new Gamepad.Output() {
            public void key(int code, boolean down) {
                events.add((down ? "+" : "-") + code);
            }

            public void moveMouse(int dx, int dy) { }
        }, Map.of("cross", "ENTER"), Map.of("Racing", Map.of("cross", "SPACE", "r2", "UP"), "broken", Map.of("cross", "nonsense")), false);

        g.apply(1, Gamepad.CROSS, 0, 0, 0, 0, 1000);
        assertEquals(Set.of(KeyEvent.VK_ENTER), g.heldCodes()); // the global choice

        events.clear();
        g.useProfile(" racing "); // the layout was opened on the phone; case and spaces do not matter
        assertEquals(List.of("-" + KeyEvent.VK_ENTER), events, "a key held under the old meaning is let go");
        assertFalse(g.isHolding());

        g.apply(2, Gamepad.CROSS | Gamepad.R2, 0, 0, 0, 0, 1010);
        assertEquals(Set.of(KeyEvent.VK_SPACE, KeyEvent.VK_UP), g.heldCodes());

        events.clear();
        g.useProfile("Racing"); // same keys again: nothing is released
        assertTrue(events.isEmpty());
        assertTrue(g.isHolding());

        g.useProfile("a game without a profile"); // back to the global keys
        g.apply(3, Gamepad.CROSS, 0, 0, 0, 0, 1020);
        assertEquals(Set.of(KeyEvent.VK_ENTER), g.heldCodes());

        g.useProfile("broken"); // a bad key name in a profile is ignored, the other keys stay
        g.apply(4, Gamepad.CROSS, 0, 0, 0, 0, 1030);
        assertEquals(Set.of(KeyEvent.VK_ENTER), g.heldCodes());
        g.useProfile(null);
    }

    @Test
    void everyDefaultIsAKnownKey() {
        Map<String, Integer> d = Gamepad.defaults();
        assertEquals(20, d.size());
        d.forEach((name, code) -> assertTrue(code > 0, name));
    }

    @Test
    void theUdpPacketReachesThePad() {
        List<int[]> got = new ArrayList<>();
        UdpInputServer server = new UdpInputServer(new UdpInputServer.Pointer() {
            public void move(int dx, int dy) { }
            public void click(int b) { }
            public void button(int b, boolean down) { }
            public void scroll(int w) { }
            public void gamepad(int seq, int buttons, int lx, int ly, int rx, int ry) {
                got.add(new int[]{seq, buttons, lx, ly, rx, ry});
            }
        }, FakePhone.KEY, null);
        byte[] key = FakePhone.KEY.getBytes(StandardCharsets.UTF_8);
        // C5 02 06, seq 513 (0x0201), buttons 0x2021, lx 127, ly -128, rx -1, ry 5
        byte[] body = {(byte) 0xC5, 2, 6, 0x01, 0x02, 0x21, 0x20, 127, (byte) -128, (byte) -1, 5};

        assertTrue(server.handle(UdpInputServer.sign(key, body)));
        assertArrayEquals(new int[]{513, 0x2021, 127, -128, -1, 5}, got.get(0));

        assertFalse(server.handle(body), "unsigned");
        assertFalse(server.handle(UdpInputServer.sign(key, new byte[]{(byte) 0xC5, 2, 6, 1, 2})), "too short");
        assertEquals(1, got.size());
    }

    @Test
    void theTaskManagerIsToldToLookNowWhenThePhoneOpensIt() {
        CasterTools tools = new CasterTools(new CasterSettings(), () -> null);
        int[] pokes = {0};
        tools.setToolsPoke(() -> pokes[0]++);
        InputExecutor input = new InputExecutor(tools, null, null, false);
        input.execute("tools:now");
        input.execute("tools:now");
        assertEquals(2, pokes[0]);
        input.shutdown();

        // a poke wakes the pusher's wait at once (it must not sleep out its half second)
        ToolsPusher pusher = new ToolsPusher(() -> null, tools);
        Thread t = new Thread(pusher);
        t.setDaemon(true);
        t.start();
        pusher.poke();
        pusher.stop();
        assertDoesNotThrow(() -> t.join(2000));
        assertFalse(t.isAlive(), "the pusher ends promptly after stop()");
    }

    @Test
    void theHttpCommandCarriesTheSameState() {
        assertArrayEquals(new int[]{7, 32, -100, 50, 0, 127}, InputExecutor.parseGamepad("7,32,-100,50,0,127"));
        assertArrayEquals(new int[]{1, 2, 3, 4, 5, 6}, InputExecutor.parseGamepad(" 1, 2 ,3,4,5,6 "));
        assertNull(InputExecutor.parseGamepad("7,32,-100"));
        assertNull(InputExecutor.parseGamepad("a,b,c,d,e,f"));
        assertNull(InputExecutor.parseGamepad(""));
    }

    @Test
    void aKeyCanBeACombinationAndTheStickPressesAreButtons() {
        Gamepad g = newPad(Map.of("cross", "CTRL+C", "l3", "MOUSE3"));
        g.apply(1, Gamepad.CROSS, 0, 0, 0, 0, 1000);
        assertEquals(Set.of(KeyEvent.VK_CONTROL, KeyEvent.VK_C), g.heldCodes());
        g.apply(2, Gamepad.CROSS | Gamepad.L3 | Gamepad.R3, 0, 0, 0, 0, 1020);
        assertTrue(g.heldCodes().contains(Gamepad.MOUSE + 3));
        assertTrue(g.heldCodes().contains(KeyEvent.VK_V)); // R3 default
        g.apply(3, 0, 0, 0, 0, 0, 1040);
        assertTrue(g.heldCodes().isEmpty());
    }

    @Test
    void keyTextIsCheckedAndRoundTrips() {
        assertArrayEquals(new int[]{KeyEvent.VK_CONTROL, KeyEvent.VK_SHIFT, KeyEvent.VK_M}, Gamepad.codesFor("ctrl+shift+m"));
        assertNull(Gamepad.codesFor("A+B+C+D+E"));   // more than four keys
        assertNull(Gamepad.codesFor("NOTAKEY"));
        assertNull(Gamepad.codesFor("?"));
        assertNull(Gamepad.codesFor("CTRL+"));
        assertEquals("CTRL+C", Gamepad.text(Gamepad.codesFor("CTRL+C")));
        assertEquals("SPACE", Gamepad.defaultText("cross"));
        assertEquals("MOUSE1", Gamepad.text(Gamepad.codesFor("mouse1")));
        assertEquals(20, Gamepad.controlNames().size());
    }

    @Test
    void theKeyPageNamesKeysTheWayTheSettingsFileReadsThem() {
        for (javafx.scene.input.KeyCode c : new javafx.scene.input.KeyCode[]{
                javafx.scene.input.KeyCode.A, javafx.scene.input.KeyCode.DIGIT5, javafx.scene.input.KeyCode.CONTROL,
                javafx.scene.input.KeyCode.ESCAPE, javafx.scene.input.KeyCode.F5, javafx.scene.input.KeyCode.SPACE,
                javafx.scene.input.KeyCode.UP, javafx.scene.input.KeyCode.TAB, javafx.scene.input.KeyCode.ENTER}) {
            String name = GamepadPage.keyName(c);
            assertNotNull(name, c.name());
            assertTrue(Gamepad.codeFor(name) > 0, name);
        }
        assertEquals("5", GamepadPage.keyName(javafx.scene.input.KeyCode.DIGIT5));
        assertEquals("CTRL", GamepadPage.keyName(javafx.scene.input.KeyCode.CONTROL));
        assertNull(GamepadPage.keyName(null));
    }

    @Test
    void settingsCanBeChangedWhileRunningAndAGameKeepsItsOwnKeys() {
        Gamepad g = newPad(null);
        g.useProfile("Racing");
        assertEquals(List.of("Racing"), g.seenProfiles());
        g.apply(1, Gamepad.CROSS, 0, 0, 0, 0, 1000);
        assertEquals(Set.of(KeyEvent.VK_SPACE), g.heldCodes());

        // keys edited on the PC: whatever is held is let go, then the new key is used
        g.configure(Map.of("cross", "X"), Map.of("racing", Map.of("cross", "Z")), 30);
        assertTrue(g.heldCodes().isEmpty());
        g.apply(2, Gamepad.CROSS, 0, 0, 0, 0, 1020);
        assertEquals(Set.of(KeyEvent.VK_Z), g.heldCodes()); // the game's key beats the all-games key
        g.apply(3, 0, 0, 0, 0, 0, 1040);

        g.useProfile("Other");
        g.apply(4, Gamepad.CROSS, 0, 0, 0, 0, 1060);
        assertEquals(Set.of(KeyEvent.VK_X), g.heldCodes());
        assertEquals(List.of("Racing", "Other"), g.seenProfiles());
    }

    @Test
    void aCombinationGoesDownModifierFirstAndComesUpModifierLast() {
        for (String combo : new String[]{"ALT+1", "WIN+D", "CTRL+SHIFT+M", "C+CTRL"}) {
            events.clear();
            Gamepad g = newPad(Map.of("cross", combo));
            g.apply(1, Gamepad.CROSS, 0, 0, 0, 0, 1000);
            g.apply(2, 0, 0, 0, 0, 0, 1020);
            int[] codes = Gamepad.codesFor(combo);
            int n = codes.length;
            assertEquals(2 * n, events.size(), combo + " " + events);
            for (int i = 0; i < n; i++) {
                assertEquals("+" + codes[i], events.get(i), combo + " down " + events);
                assertEquals("-" + codes[n - 1 - i], events.get(n + i), combo + " up " + events);
            }
            int lastModifierIndex = -1;
            for (int i = 0; i < n; i++) {
                if (Gamepad.text(new int[]{codes[i]}).matches("CTRL|SHIFT|ALT|WINDOWS")) {
                    lastModifierIndex = i;
                }
            }
            assertTrue(lastModifierIndex < n - 1, combo + ": a normal key comes after the modifiers");
        }
    }

    @Test
    void theHttpFallbackCarriesTheStickPresses() {
        int[] s = InputExecutor.parseGamepad("5," + (Gamepad.L3 | Gamepad.R3) + ",0,0,0,0");
        assertEquals(Gamepad.L3 | Gamepad.R3, s[1]);
        pad.apply(s[0], s[1], s[2], s[3], s[4], s[5], 1000);
        assertEquals(Set.of(KeyEvent.VK_CONTROL, KeyEvent.VK_V), pad.heldCodes());
    }

    @Test
    void theSavedMouseSpeedIsInUseFromTheStart() throws Exception {
        CasterSettings settings = new CasterSettings();
        settings.gamepadMouseSpeed = 44;
        CasterClient client = new CasterClient(settings, new CasterClient.Listener() {
            public void onStatus(String text, boolean connected) { }
            public void onCommandCount(long total) { }
            public void onNote(String text) { }
        });
        java.lang.reflect.Field f = CasterClient.class.getDeclaredField("input");
        f.setAccessible(true);
        java.lang.reflect.Field g = InputExecutor.class.getDeclaredField("gamepad");
        g.setAccessible(true);
        Gamepad pad = (Gamepad) g.get(f.get(client));
        java.lang.reflect.Field speed = Gamepad.class.getDeclaredField("mouseSpeed");
        speed.setAccessible(true);
        assertEquals(44.0, (double) speed.get(pad));
        client.stop();
    }
}
