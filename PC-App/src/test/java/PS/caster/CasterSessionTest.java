package PS.caster;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** The whole PC app against a fake phone (the phone side is written from LocalMediaServer.kt). */
class CasterSessionTest {

    @TempDir
    Path dir;
    FakePhone phone;
    CasterClient client;
    final List<String> statuses = new CopyOnWriteArrayList<>();
    volatile boolean connected;

    @BeforeEach
    void setUp() throws Exception {
        System.setProperty("pcoid.caster.dir", dir.toString());
        phone = new FakePhone();
        client = new CasterClient(CasterSettings.load(), new CasterClient.Listener() {
            public void onStatus(String text, boolean c) {
                statuses.add(text);
                connected = c;
            }

            public void onCommandCount(long total) { }

            public void onNote(String text) { }
        });
    }

    @AfterEach
    void tearDown() {
        client.stop();
        phone.close();
        System.clearProperty("pcoid.caster.dir");
    }

    static void await(String what, BooleanSupplier cond) throws Exception {
        long end = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < end) {
            if (cond.getAsBoolean()) return;
            Thread.sleep(40);
        }
        fail("timed out waiting for: " + what);
    }

    private void pairWithCode() throws Exception {
        client.pair("127.0.0.1", phone.port, FakePhone.CODE);
        await("connected", () -> connected);
    }

    @Test
    void pairingWithTheCodeConnectsAndSavesTheKey() throws Exception {
        pairWithCode();
        CasterSettings saved = CasterSettings.load();
        assertTrue(saved.isPaired());
        assertEquals("Fake Phone", saved.phoneName);
        assertEquals(FakePhone.KEY, saved.key);
        assertTrue(saved.clientId.matches("[A-Za-z0-9]{32}"));
        await("events call", () -> phone.lastEventsQuery.contains("id=" + saved.clientId));
        assertTrue(phone.lastEventsQuery.contains("os="));
        assertFalse(statuses.stream().anyMatch(s -> s.contains(FakePhone.KEY)), "the key must never be shown");
    }

    @Test
    void thePcTellsThePhoneWhetherItsUdpPacketsArrive() throws Exception {
        pairWithCode();
        // nothing has come in over UDP yet: the phone must use the normal channel for the mouse
        await("first poll", () -> phone.lastEventsQuery != null && phone.lastEventsQuery.contains("udp=0"));
        int port = client.udpPort();
        assertTrue(port > 0);

        // the phone's silent probe packet (move 0,0) arrives and is signed with the pairing key
        byte[] probe = UdpInputServer.sign(FakePhone.KEY.getBytes(StandardCharsets.UTF_8), new byte[]{(byte) 0xC5, 2, 1, 0, 0, 0, 0});
        try (java.net.DatagramSocket s = new java.net.DatagramSocket()) {
            s.send(new java.net.DatagramPacket(probe, probe.length, java.net.InetAddress.getByName("127.0.0.1"), port));
        }
        await("udp reported as working", () -> phone.lastEventsQuery != null && phone.lastEventsQuery.contains("udp=1"));
    }

    @Test
    void pairingByApprovalOnThePhone() throws Exception {
        client.pair("127.0.0.1", phone.port, "");
        await("connected", () -> connected);
        assertTrue(statuses.contains("Waiting for you to accept on the phone…"));
        assertEquals(FakePhone.KEY, CasterSettings.load().key);
    }

    @Test
    void aWrongCodeFallsBackToApproval() throws Exception {
        client.pair("127.0.0.1", phone.port, "000000");
        await("connected", () -> connected);
        assertTrue(phone.pairStatusCalls.get() >= 2);
    }

    @Test
    void aDeniedPairingIsReportedAndNothingIsSaved() throws Exception {
        phone.denyPairing = true;
        client.pair("127.0.0.1", phone.port, "");
        await("denied", () -> statuses.contains("The phone said no"));
        assertFalse(CasterSettings.load().isPaired());
    }

    @Test
    void noPhoneAtTheAddress() throws Exception {
        client.pair("127.0.0.1", 1, "");
        await("message", () -> statuses.contains("No Caster phone answered at that address"));
    }

    @Test
    void badCommandsFromThePhoneDoNotStopTheLoop() throws Exception {
        pairWithCode();
        // headless test JVM: no Robot, so input commands are parsed and dropped; system actions are not sent
        for (String c : new String[]{"m:5,5", "m:garbage", "c:1", "md:1", "mu:1", "s:2", "sh:-1", "k:1,6", "k:0,0",
                "mk:9999", "t:hello", "t:h\u00e9llo \u20ac", "sys:unknown", "nonsense", ":", "url:file:///etc/passwd",
                "kill:abc", "kill:1", "app:Not An App", "x:1"}) {
            phone.commands.add(c);
        }
        int before = phone.eventsCalls.get();
        await("commands consumed", () -> phone.commands.isEmpty() && phone.eventsCalls.get() > before + 1);
        assertTrue(connected);
    }

    @Test
    void commandsAreRefusedUntilTheUserAllowsThem() throws Exception {
        pairWithCode();
        phone.commands.add("run:abc123:echo should-not-run");
        await("refusal posted", () -> phone.dataPosts.stream().anyMatch(p -> p.contains("run_output")));
        JsonObject o = runOutput("abc123");
        assertTrue(o.get("error").getAsBoolean());
        assertFalse(o.get("output").getAsString().contains("should-not-run\n"));
        assertTrue(o.get("output").getAsString().contains("switched off"));
    }

    private JsonObject runOutput(String id) {
        return phone.dataPosts.stream().map(p -> JsonParser.parseString(p).getAsJsonObject())
                .filter(j -> "run_output".equals(j.get("type").getAsString()) && id.equals(j.get("id").getAsString()))
                .findFirst().orElseThrow();
    }

    @Test
    void allowedCommandsRunAndReportBack() throws Exception {
        client.settings().allowCommands = true;
        pairWithCode();
        phone.commands.add("run:run1:echo from-the-pc");
        phone.commands.add("run:bad id:echo x"); // invalid id: ignored
        await("output posted", () -> phone.dataPosts.stream().anyMatch(p -> p.contains("\"run1\"")));
        JsonObject o = runOutput("run1");
        assertFalse(o.get("error").getAsBoolean());
        assertEquals(0, o.get("exit").getAsInt());
        assertTrue(o.get("output").getAsString().contains("from-the-pc"));
        assertTrue(phone.dataPosts.stream().noneMatch(p -> p.contains("bad id")));
    }

    @Test
    void statsAndTaskDataAreSentWhenTheyAreWanted() throws Exception {
        pairWithCode();
        await("stats", () -> !phone.statsPosts.isEmpty());
        JsonObject stats = JsonParser.parseString(phone.statsPosts.get(0)).getAsJsonObject();
        assertTrue(stats.has("ts"));
        await("processes and apps", () -> phone.dataPosts.stream().anyMatch(p -> p.contains("\"processes\""))
                && phone.dataPosts.stream().anyMatch(p -> p.contains("\"apps\"")));
        JsonObject procs = phone.dataPosts.stream().map(p -> JsonParser.parseString(p).getAsJsonObject())
                .filter(j -> "processes".equals(j.get("type").getAsString())).findFirst().orElseThrow();
        assertTrue(procs.getAsJsonArray("items").size() > 0);
        assertTrue(procs.getAsJsonArray("items").get(0).getAsJsonObject().has("pid"));
        assertTrue(phone.dataPosts.get(0).getBytes(StandardCharsets.UTF_8).length < 256 * 1024);
    }

    @Test
    void nothingIsCollectedWhileThePhoneIsNotLooking() throws Exception {
        phone.wantTasks = false;
        phone.wantApps = false;
        pairWithCode();
        await("stats", () -> !phone.statsPosts.isEmpty());
        Thread.sleep(2500);
        assertTrue(phone.dataPosts.isEmpty());
    }

    @Test
    void pictureFramesAreSentOnlyWhileLiveViewIsOn() throws Exception {
        phone.liveViewOn = false;
        CasterSettings s = CasterSettings.load();
        CasterApi api = new CasterApi("127.0.0.1", phone.port, FakePhone.KEY);
        List<String> notes = new CopyOnWriteArrayList<>();
        FramePusher pusher = new FramePusher(() -> api, s, notes::add, cfg -> {
            var img = new java.awt.image.BufferedImage(64, 32, java.awt.image.BufferedImage.TYPE_INT_RGB);
            return FramePusher.encode(img, cfg.quality());
        });
        Thread t = new Thread(pusher);
        t.setDaemon(true);
        t.start();
        try {
            Thread.sleep(1200);
            assertTrue(phone.frames.isEmpty(), "no frames while the live view is off");
            phone.liveViewOn = true;
            await("frames", () -> phone.frames.size() >= 3);
            byte[] f = phone.frames.get(0);
            assertEquals((byte) 0xFF, f[0]);
            assertEquals((byte) 0xD8, f[1]);
            phone.liveViewOn = false;
            Thread.sleep(600);
            int n = phone.frames.size();
            Thread.sleep(800);
            assertTrue(phone.frames.size() <= n + 1, "frames stop when the live view is turned off");
        } finally {
            pusher.stop();
            t.interrupt();
        }
    }

    @Test
    void configParsingFollowsThePhonesWishes() {
        var r = new CasterApi.Result(200, ("{\"active\":true,\"config\":{\"max_width\":99999,\"quality\":5,\"fps\":0,\"monitor\":2,\"src\":\"webcam\"}}")
                .getBytes(StandardCharsets.UTF_8));
        FramePusher.Config c = FramePusher.Config.parse(r);
        assertTrue(c.active());
        assertEquals(3840, c.maxWidth());
        assertEquals(20, c.quality());
        assertEquals(1, c.fps());
        assertEquals(2, c.monitor());
        assertEquals("webcam", c.source());
        // an older phone / a config without "src": the screen
        var old = FramePusher.Config.parse(new CasterApi.Result(200, "{\"active\":false}".getBytes(StandardCharsets.UTF_8)));
        assertFalse(old.active());
        assertEquals("screen", old.source());
    }

    @Test
    void aRevokedKeyEndsTheSessionAndForgetsTheKey() throws Exception {
        pairWithCode();
        phone.revokeKey = true;
        await("expired", () -> statuses.contains("The phone forgot this PC. Pair again."));
        assertNull(CasterSettings.load().key);
    }

    @Test
    void forgettingThePhoneSaysByeAndClearsTheSettings() throws Exception {
        pairWithCode();
        client.forget();
        await("bye", () -> phone.lastEventsQuery.contains("bye=1"));
        assertFalse(CasterSettings.load().isPaired());
    }

    @Test
    void clipboardAndFilesGoToThePhone(@TempDir Path other) throws Exception {
        pairWithCode();
        assertTrue(client.sendClipboard("hello clipboard"));
        assertTrue(phone.clipboardPosts.get(0).contains("hello clipboard"));
        assertEquals("from phone", client.fetchClipboard());
        File f = other.resolve("note.txt").toFile();
        Files.writeString(f.toPath(), "12345");
        assertTrue(client.sendFile(f));
        assertEquals("note.txt:5", phone.uploads.get(0));
    }

    @Test
    void theLoopSurvivesThePhoneGoingAway() throws Exception {
        pairWithCode();
        phone.close();
        await("reconnecting", () -> statuses.stream().anyMatch(s -> s.startsWith("Reconnecting")));
        assertTrue(client.settings().isPaired());
        phone = new FakePhone(); // tearDown closes this one
    }

    @Test
    void scanningTheQrCodePairsWithoutTyping() throws Exception {
        String uri = client.startQrPairing();
        assertNotNull(uri);
        assertTrue(uri.startsWith("caster-pc://pair?id="));
        java.net.URI u = java.net.URI.create(uri);
        var q = new java.util.HashMap<String, String>();
        for (String part : u.getRawQuery().split("&")) {
            int eq = part.indexOf('=');
            q.put(part.substring(0, eq), java.net.URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
        }
        String base = "http://127.0.0.1:" + q.get("port") + "/pair?phone=Fake%20Phone&key=" + FakePhone.KEY
                + "&server=" + java.net.URLEncoder.encode("http://127.0.0.1:" + phone.port, StandardCharsets.UTF_8);
        var http = java.net.http.HttpClient.newHttpClient();
        // wrong secret: refused
        var bad = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "&secret=nope")).build(),
                java.net.http.HttpResponse.BodyHandlers.discarding());
        assertEquals(401, bad.statusCode());
        assertFalse(CasterSettings.load().isPaired());
        // a key that is not letters/digits is refused even with the right secret
        var odd = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(base.replace(FakePhone.KEY, "bad%20key!!!!") + "&secret=" + q.get("secret"))).build(),
                java.net.http.HttpResponse.BodyHandlers.discarding());
        assertEquals(400, odd.statusCode());
        // the right secret: paired and connected
        var good = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "&secret=" + q.get("secret"))).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertEquals(200, good.statusCode());
        assertTrue(good.body().contains("connected"));
        await("connected", () -> connected);
        assertEquals(FakePhone.KEY, CasterSettings.load().key);
        // the secret is used up
        var again = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "&secret=" + q.get("secret"))).build(),
                java.net.http.HttpResponse.BodyHandlers.discarding());
        assertEquals(401, again.statusCode());
        assertNotEquals(uri, client.qrText());
    }

    @Test
    void thePhonesMicrophoneIsFetched() throws Exception {
        pairWithCode();
        phone.audio.add(new byte[3200]); // 0.1 s of silence: audible on a real PC only as nothing
        await("audio fetched", () -> phone.audio.isEmpty() && phone.audioCalls.get() > 0);
    }

    @Test
    void aPhoneAddressWithHttpsIsExplainedNotIgnored() throws Exception {
        assertFalse(CasterApi.answersHttps("127.0.0.1", phone.port)); // a plain HTTP port is not TLS
        client.startQrPairing();
        var notes = new CopyOnWriteArrayList<String>();
        CasterClient c2 = new CasterClient(CasterSettings.load(), new CasterClient.Listener() {
            public void onStatus(String t, boolean c) { }
            public void onCommandCount(long n) { }
            public void onNote(String t) { notes.add(t); }
        });
        try {
            String uri = c2.startQrPairing();
            var q = new java.util.HashMap<String, String>();
            for (String part : java.net.URI.create(uri).getRawQuery().split("&")) {
                int eq = part.indexOf('=');
                q.put(part.substring(0, eq), java.net.URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
            }
            var r = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                    "http://127.0.0.1:" + q.get("port") + "/pair?phone=P&key=" + FakePhone.KEY + "&secret=" + q.get("secret")
                            + "&server=" + java.net.URLEncoder.encode("https://127.0.0.1:8443", StandardCharsets.UTF_8))).build(),
                    java.net.http.HttpResponse.BodyHandlers.discarding());
            assertEquals(400, r.statusCode());
            assertTrue(notes.stream().anyMatch(n -> n.contains("HTTPS")));
            assertFalse(CasterSettings.load().isPaired());
        } finally {
            c2.stop();
        }
    }
}
