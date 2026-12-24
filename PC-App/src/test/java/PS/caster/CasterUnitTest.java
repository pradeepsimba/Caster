package PS.caster;

import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CasterUnitTest {

    @Test
    void hidKeysMapToJavaKeys() {
        assertEquals(KeyEvent.VK_A, Hid.toVirtualKey(0x04));
        assertEquals(KeyEvent.VK_Z, Hid.toVirtualKey(0x1D));
        assertEquals(KeyEvent.VK_1, Hid.toVirtualKey(0x1E));
        assertEquals(KeyEvent.VK_0, Hid.toVirtualKey(0x27));
        assertEquals(KeyEvent.VK_ENTER, Hid.toVirtualKey(0x28));
        assertEquals(KeyEvent.VK_F1, Hid.toVirtualKey(0x3A));
        assertEquals(KeyEvent.VK_F5, Hid.toVirtualKey(0x3E)); // the presentation "start" button
        assertEquals(KeyEvent.VK_F12, Hid.toVirtualKey(0x45));
        assertEquals(KeyEvent.VK_PRINTSCREEN, Hid.toVirtualKey(0x46)); // the macro deck's "Shot"
        assertEquals(KeyEvent.VK_PAGE_DOWN, Hid.toVirtualKey(0x4E));
        assertEquals(KeyEvent.VK_RIGHT, Hid.toVirtualKey(0x4F));
        assertEquals(KeyEvent.VK_LEFT, Hid.toVirtualKey(0x50));
        assertEquals(KeyEvent.VK_B, Hid.toVirtualKey(0x05)); // presentation "black screen"
        assertEquals(-1, Hid.toVirtualKey(0xFF));
        assertEquals(-1, Hid.toVirtualKey(0));
    }

    @Test
    void onlyHttpLinksAreAccepted() {
        assertNotNull(CasterTools.validUrl("https://example.com/path?q=1"));
        assertNotNull(CasterTools.validUrl("  http://example.com "));
        assertNull(CasterTools.validUrl("file:///C:/Windows/System32/cmd.exe"));
        assertNull(CasterTools.validUrl("javascript:alert(1)"));
        assertNull(CasterTools.validUrl("ms-msdt:/id PCWDiagnostic"));
        assertNull(CasterTools.validUrl("example.com"));
        assertNull(CasterTools.validUrl("https://"));
        assertNull(CasterTools.validUrl("-oProxyCommand=x"));
        assertNull(CasterTools.validUrl("http://a b"));
        assertNull(CasterTools.validUrl(null));
        assertNull(CasterTools.validUrl("http://example.com/" + "a".repeat(3000)));
        assertNull(CasterTools.validUrl("http:///nohost"));
        assertEquals(URI.create("http://x.y/"), CasterTools.validUrl("http://x.y/"));
    }

    @Test
    void processLinesAreParsedAndSortedBusiestFirst() {
        String raw = "100 1.5 2.0 System Idle\r\n200 40,5 3.5 chrome.exe\n300 0 0 My Program With Spaces\nbroken line\n";
        List<CasterTools.Proc> procs = CasterTools.parseProcesses(raw);
        assertEquals(3, procs.size());
        assertEquals("My Program With Spaces", procs.get(2).name());
        assertEquals(40.5, procs.get(1).cpu(), 1e-9); // decimal comma of some locales
        var json = com.google.gson.JsonParser.parseString(CasterTools.processesJson(procs)).getAsJsonObject();
        assertEquals("processes", json.get("type").getAsString());
        assertEquals(200, json.getAsJsonArray("items").get(0).getAsJsonObject().get("pid").getAsInt());
    }

    @Test
    void applicationListIsDeduplicated() {
        assertEquals(List.of("A", "B"), CasterTools.parseApplications("A\n\n B \nA\r\n"));
    }

    @Test
    void shellCommandOutputIsCaptured() throws Exception {
        CasterTools.RunResult r = CasterTools.runShell("echo hello-caster");
        assertTrue(r.output().contains("hello-caster"), r.output());
        assertEquals(0, r.exit());
        assertFalse(r.timedOut());
        CasterTools.RunResult bad = CasterTools.runShell("exit 3");
        assertEquals(3, bad.exit());
    }

    @Test
    void udpPacketsNeedTheRightKey() {
        List<String> seen = new ArrayList<>();
        UdpInputServer.Pointer rec = new UdpInputServer.Pointer() {
            public void move(int dx, int dy) { seen.add("m" + dx + "," + dy); }
            public void click(int b) { seen.add("c" + b); }
            public void button(int b, boolean down) { seen.add((down ? "d" : "u") + b); }
            public void scroll(int w) { seen.add("s" + w); }
        };
        byte[] key = FakePhone.KEY.getBytes(StandardCharsets.UTF_8);
        UdpInputServer server = new UdpInputServer(rec, FakePhone.KEY, null);

        // move dx=-5 dy=7: C5 02 01 <i16 le> <i16 le>
        byte[] move = {(byte) 0xC5, 2, 1, (byte) 0xFB, (byte) 0xFF, 7, 0};
        assertTrue(server.handle(UdpInputServer.sign(key, move)));
        assertTrue(server.handle(UdpInputServer.sign(key, new byte[]{(byte) 0xC5, 2, 2, 1})));
        assertTrue(server.handle(UdpInputServer.sign(key, new byte[]{(byte) 0xC5, 2, 3, (byte) 0xFF, (byte) 0xFF})));
        assertTrue(server.handle(UdpInputServer.sign(key, new byte[]{(byte) 0xC5, 2, 4, 1})));
        assertTrue(server.handle(UdpInputServer.sign(key, new byte[]{(byte) 0xC5, 2, 5, 1})));
        assertEquals(List.of("m-5,7", "c1", "s-1", "d1", "u1"), seen);

        seen.clear();
        assertFalse(server.handle(UdpInputServer.sign("wrong-key-wrong-key-wrong-key-12".getBytes(StandardCharsets.UTF_8), move)));
        byte[] tampered = UdpInputServer.sign(key, move);
        tampered[3] = 0x10;
        assertFalse(server.handle(tampered));
        assertFalse(server.handle(move)); // unsigned (old protocol version) is refused
        assertFalse(server.handle(new byte[]{1, 2, 3}));
        assertTrue(seen.isEmpty());
    }

    @Test
    void theUdpServerKnowsWhetherPacketsArrive() {
        byte[] key = FakePhone.KEY.getBytes(StandardCharsets.UTF_8);
        UdpInputServer server = new UdpInputServer(new UdpInputServer.Pointer() {
            public void move(int dx, int dy) { }
            public void click(int b) { }
            public void button(int b, boolean down) { }
            public void scroll(int w) { }
        }, FakePhone.KEY, null);
        assertFalse(server.receivedWithin(30_000));

        // a packet with a wrong key, an unsigned one and junk do not count
        byte[] probe = {(byte) 0xC5, 2, 1, 0, 0, 0, 0}; // move 0,0: the phone's harmless probe
        server.handle(UdpInputServer.sign("wrong-key-wrong-key-wrong-key-12".getBytes(StandardCharsets.UTF_8), probe));
        server.handle(probe);
        server.handle(new byte[]{1, 2, 3});
        assertFalse(server.receivedWithin(30_000));

        assertTrue(server.handle(UdpInputServer.sign(key, probe)));
        assertTrue(server.receivedWithin(30_000));
    }

    @Test
    void virtualAdaptersAreRecognisedSoRealOnesComeFirst() {
        assertTrue(CasterDiscovery.looksVirtual("vEthernet (WSL (Hyper-V firewall))"));
        assertTrue(CasterDiscovery.looksVirtual("VMware Virtual Ethernet Adapter for VMnet8"));
        assertTrue(CasterDiscovery.looksVirtual("docker0"));
        assertFalse(CasterDiscovery.looksVirtual("Realtek RTL8852BE WiFi 6 802.11ax PCIe Adapter"));
        assertFalse(CasterDiscovery.looksVirtual("Ethernet"));
        assertFalse(CasterDiscovery.looksVirtual("wlan0"));
        assertFalse(CasterDiscovery.looksVirtual(null));
    }

    @Test
    void theQrCodeCarriesEveryAddressOfThisPc() {
        QrPairServer qr = new QrPairServer((phone, base, key) -> { });
        String uri = qr.uri("abcdefgh12345678", "My PC", "10.120.93.86,192.168.0.119");
        assertTrue(uri.contains("host=10.120.93.86%2C192.168.0.119"), uri);
    }

    @Test
    void firewallHelpersQuoteAndRefuseOddPaths() {
        assertTrue(WindowsFirewall.validProgram("C:\\Program Files\\Caster\\Caster.exe"));
        assertTrue(WindowsFirewall.validProgram("F:\\Unity_projects\\Caster\\PC-App\\build\\jpackage\\Caster\\Caster.exe"));
        assertFalse(WindowsFirewall.validProgram(null));
        assertFalse(WindowsFirewall.validProgram("Caster.exe"));
        assertFalse(WindowsFirewall.validProgram("C:\\x\\notes.txt"));
        assertFalse(WindowsFirewall.validProgram("C:\\x\\a\"; Remove-Item *.exe"));
        assertFalse(WindowsFirewall.validProgram("C:\\x\\a\n.exe"));

        assertEquals("'C:\\Users\\o''brien\\Caster.exe'", WindowsFirewall.quote("C:\\Users\\o'brien\\Caster.exe"));
        String script = WindowsFirewall.repairScript("C:\\Users\\o'brien\\Caster.exe");
        assertTrue(script.contains("'C:\\Users\\o''brien\\Caster.exe'"));
        assertTrue(script.contains("Remove-NetFirewallRule"));
        assertFalse(script.contains("Get-NetFirewallRule |\n  Where")); // never "every rule", always filtered by this program
        // -EncodedCommand is base64 of UTF-16LE
        String decoded = new String(java.util.Base64.getDecoder().decode(WindowsFirewall.encode("ab")), java.nio.charset.StandardCharsets.UTF_16LE);
        assertEquals("ab", decoded);

        assertEquals(WindowsFirewall.Status.OK, WindowsFirewall.parse("#< CLIXML\nOK\n<Objs>progress</Objs>"));
        assertEquals(WindowsFirewall.Status.BLOCKED, WindowsFirewall.parse("BLOCKED\r\n"));
        assertEquals(WindowsFirewall.Status.MISSING, WindowsFirewall.parse("MISSING"));
        assertEquals(WindowsFirewall.Status.UNKNOWN, WindowsFirewall.parse("error text"));
        assertEquals(WindowsFirewall.Status.UNKNOWN, WindowsFirewall.parse(null));
    }

    @Test
    void jpegEncoderMakesJpegs() throws Exception {
        var img = new java.awt.image.BufferedImage(400, 200, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var scaled = FramePusher.scale(img, 100);
        assertEquals(100, scaled.getWidth());
        assertEquals(50, scaled.getHeight());
        byte[] jpeg = FramePusher.encode(scaled, 60);
        assertEquals((byte) 0xFF, jpeg[0]);
        assertEquals((byte) 0xD8, jpeg[1]);
    }

    @Test
    void settingsIdsAreValidAndUnpairForgetsTheKey() {
        String id = CasterSettings.newId();
        assertTrue(id.matches("[A-Za-z0-9]{32}"));
        CasterSettings s = new CasterSettings();
        assertFalse(s.isPaired());
        s.key = "k";
        s.phoneHost = "h";
        assertTrue(s.isPaired());
        s.unpair();
        assertFalse(s.isPaired());
    }

    @Test
    void superShortcutsAreNamedForXdotool() {
        assertEquals("super", Hid.xdotoolCombo(Hid.META, 0));
        assertEquals("super+d", Hid.xdotoolCombo(Hid.META, 0x07));
        assertEquals("ctrl+super+Left", Hid.xdotoolCombo(Hid.CTRL | Hid.META, 0x50));
        assertNull(Hid.xdotoolCombo(Hid.META, 0x99));
    }
}
