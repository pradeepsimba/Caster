package PS.caster;

import PS.platform.OperatingSystem;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.File;
import java.net.InetAddress;
import java.util.List;
import java.util.function.Consumer;

/**
 * The PC side of the Caster phone app's "PC remote": finds and pairs with the phone, then keeps a session
 * running (command channel, UDP input, screen/camera pictures, statistics, task manager data).
 *
 * <p>Every network call runs on daemon threads, never on the caller's (the UI) thread.
 */
public final class CasterClient {

    /** Callbacks arrive on background threads. */
    public interface Listener {
        void onStatus(String text, boolean connected);

        void onCommandCount(long total);

        /** Something the user may want to know (camera missing, ...). */
        void onNote(String text);

        /** A file sent from the phone was saved. */
        default void onFileReceived(java.nio.file.Path file) {
        }
    }

    public record Phone(String host, int port, String name) {}

    /** How long after its last signed packet the PC still calls the UDP path working. */
    static final long UDP_ALIVE_MS = 30_000;

    private final CasterSettings settings;
    private final Listener listener;
    private final String hostName = localHostName();
    private final CasterTools tools;
    private final InputExecutor input;

    private final Object sessionLock = new Object();
    private Session session;
    private volatile CasterApi api; // also used between sessions (clipboard, files)
    private volatile boolean pairCancel;
    private volatile int udpPort;
    private volatile Thread pairThread;
    private QrPairServer qr;
    private volatile boolean disconnected; // by the Disconnect button on this PC

    public CasterClient(CasterSettings settings, Listener listener) {
        this.settings = settings;
        this.listener = listener;
        this.tools = new CasterTools(settings, () -> api);
        this.input = new InputExecutor(tools, settings.gamepadKeys, settings.gamepadProfiles, true);
        applyGamepadSettings(); // the saved mouse speed too, not only the keys
    }

    public CasterSettings settings() {
        return settings;
    }

    /** Puts the keys chosen on the Gamepad page into use (call after changing {@code settings.gamepad*}). */
    public void applyGamepadSettings() {
        input.configureGamepad(settings.gamepadKeys, settings.gamepadProfiles, settings.gamepadMouseSpeed);
    }

    /** The game layouts the phone has had open, for the Gamepad page's list. */
    public java.util.List<String> seenGamepadLayouts() {
        return input.seenGamepadLayouts();
    }

    /** The UDP port the phone's fast mouse packets go to (0 while there is no session). */
    int udpPort() {
        return udpPort;
    }

    public boolean inputAvailable() {
        return input.hasRobot();
    }

    // ---- lifecycle ----

    /** Connects to the remembered phone, if there is one. */
    public void start() {
        if (settings.isPaired()) {
            startSession();
        } else {
            listener.onStatus("Not paired yet", false);
        }
    }

    /**
     * Starts the helper that lets the phone pair by scanning a QR code, and returns the text for the code
     * ({@code caster-pc://pair?...}), or null if this PC has no network address.
     */
    public synchronized String startQrPairing() {
        String ip = qrHosts();
        if (ip == null) {
            return null;
        }
        try {
            if (qr == null) {
                qr = new QrPairServer(new QrPairServer.Handler() {
                    @Override
                    public void paired(String phoneName, String phoneBaseUrl, String key) {
                        pairedByQr(phoneName, phoneBaseUrl, key);
                    }

                    @Override
                    public void rejected(String why) {
                        listener.onNote(why);
                    }
                });
                qr.start();
            }
            return qr.uri(settings.clientId, hostName, ip);
        } catch (Exception | Error e) { // Error: a runtime image without jdk.httpserver must not stop the window from opening
            qr = null;
            return null;
        }
    }

    /** The QR text again after a pairing used up its secret. */
    public synchronized String qrText() {
        String ip = qrHosts();
        return qr == null || ip == null ? null : qr.uri(settings.clientId, hostName, ip);
    }

    /** All of this PC's addresses, comma separated: the phone tries them in turn until one answers. */
    private static String qrHosts() {
        List<String> all = CasterDiscovery.localAddresses();
        return all.isEmpty() ? null : String.join(",", all);
    }

    private void pairedByQr(String phoneName, String phoneBaseUrl, String key) {
        try {
            java.net.URI u = new java.net.URI(phoneBaseUrl);
            settings.phoneHost = u.getHost();
            settings.phonePort = u.getPort() > 0 ? u.getPort() : 80;
            settings.phoneName = phoneName;
            settings.key = key;
            settings.save();
            qrListener.run();
            startSession();
        } catch (Exception e) {
            listener.onStatus("The QR pairing did not work: " + e.getClass().getSimpleName(), false);
        }
    }

    private volatile Runnable qrListener = () -> { };

    /** Called after a phone paired through the QR code (the code on screen is then a new one). */
    public void onQrPaired(Runnable r) {
        qrListener = r;
    }

    /** True between {@link #disconnect()} and the next connection. */
    public boolean isDisconnected() {
        return disconnected;
    }

    /** Ends the session and tells the phone, but keeps the pairing. */
    public void disconnect() {
        disconnected = true;
        Session s;
        synchronized (sessionLock) {
            s = session;
            session = null;
        }
        if (s != null) {
            daemon("Caster goodbye", () -> s.end(true)); // the goodbye is a network call: not on the UI thread
        }
        listener.onStatus("Disconnected", false);
    }

    /** Connects again after {@link #disconnect()}, also if the phone had disconnected. */
    public void connect() {
        if (!settings.isPaired()) {
            return;
        }
        listener.onStatus("Connecting…", false);
        daemon("Caster connect", () -> startSession(true));
    }

    /** Says goodbye to the phone and stops everything. */
    public void stop() {
        pairCancel = true;
        synchronized (this) {
            if (qr != null) {
                qr.stop();
                qr = null;
            }
        }
        stopSession(true);
        input.shutdown();
        tools.shutdown();
    }

    /** Forgets the phone and its key. */
    public void forget() {
        disconnected = false;
        stopSession(true);
        settings.unpair();
        settings.save();
        api = null;
        listener.onStatus("Not paired yet", false);
    }

    // ---- finding and pairing ----

    public void scan(int port, Consumer<List<CasterDiscovery.Found>> done) {
        daemon("Caster scan", () -> done.accept(CasterDiscovery.scan(port)));
    }

    /**
     * Pairs with the phone at host:port. With a code the phone accepts at once; without (or with a wrong one)
     * the phone shows an approval request that its owner has 90 s to accept.
     */
    public void pair(String host, int port, String code) {
        pairCancel = true; // ends an earlier attempt
        Thread old = pairThread;
        if (old != null) {
            old.interrupt();
        }
        pairCancel = false;
        pairThread = daemon("Caster pairing", () -> doPair(host.trim(), port, code == null ? "" : code.trim()));
    }

    public void cancelPairing() {
        pairCancel = true;
    }

    private void doPair(String host, int port, String code) {
        try {
            listener.onStatus("Looking for the phone…", false);
            String name = CasterApi.ping(host, port, 2500);
            if (name == null) {
                if (CasterApi.answersHttps(host, port)) {
                    listener.onStatus("This phone only answers over HTTPS, which this PC app does not support. "
                            + "Turn off \"HTTPS\" in Caster's sharing settings and pair again.", false);
                } else {
                    listener.onStatus("No Caster phone answered at that address", false);
                }
                return;
            }
            CasterApi a = new CasterApi(host, port, null);
            String key = null;
            if (!code.isEmpty()) {
                CasterApi.Result r = a.get("/api/pc-remote/pair/code?code=" + CasterApi.enc(code), 4000);
                if (r.ok()) {
                    key = text(r.json(), "key");
                }
            }
            if (key == null) {
                listener.onStatus("Waiting for you to accept on the phone…", false);
                a.get("/api/pc-remote/pair?id=" + CasterApi.enc(settings.clientId) + "&name=" + CasterApi.enc(hostName)
                        + "&code=" + CasterApi.enc(code), 4000);
                long deadline = System.currentTimeMillis() + 90_000;
                while (key == null && !pairCancel && System.currentTimeMillis() < deadline) {
                    Thread.sleep(600);
                    CasterApi.Result r = a.get("/api/pc-remote/pair/status?id=" + CasterApi.enc(settings.clientId), 4000);
                    JsonObject o = r.json();
                    String st = text(o, "status");
                    if ("approved".equals(st)) {
                        key = text(o, "key");
                        break;
                    }
                    if ("denied".equals(st)) {
                        listener.onStatus("The phone said no", false);
                        return;
                    }
                }
            }
            if (pairCancel) {
                return;
            }
            if (key == null || key.isBlank()) {
                listener.onStatus("Pairing timed out", false);
                return;
            }
            settings.phoneHost = host;
            settings.phonePort = port;
            settings.phoneName = name;
            settings.key = key;
            settings.save();
            startSession();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            listener.onStatus("Pairing failed: " + e.getClass().getSimpleName(), false);
        }
    }

    // ---- session ----

    private void startSession() {
        startSession(false);
    }

    private void startSession(boolean resume) {
        synchronized (sessionLock) {
            stopSession(false);
            disconnected = false;
            Session s = new Session(new CasterApi(settings.phoneHost, settings.phonePort, settings.key));
            s.resume = resume;
            session = s;
            api = s.api;
            s.begin();
        }
    }

    private void stopSession(boolean bye) {
        Session s;
        synchronized (sessionLock) {
            s = session;
            session = null;
        }
        if (s != null) {
            s.end(bye);
        }
    }

    private final class Session {
        volatile CasterApi api;
        private volatile boolean running = true;
        private final StatsPusher stats;
        private final FramePusher frames;
        private final ToolsPusher toolsPusher;
        private final MicPlayer mic;
        private volatile UdpInputServer udp;
        private volatile Thread fileThread;
        private volatile TextFocusWatcher focusWatcher;
        private long commandCount;
        volatile boolean resume; // ask the phone to take this PC back, on the first answered poll

        Session(CasterApi api) {
            this.api = api;
            this.stats = new StatsPusher(() -> this.api);
            this.frames = new FramePusher(() -> this.api, settings, listener::onNote);
            this.toolsPusher = new ToolsPusher(() -> this.api, tools);
            tools.setToolsPoke(toolsPusher::poke);
            this.mic = new MicPlayer(() -> this.api, listener::onNote);
        }

        /** Looks for files the phone wants to send; on its own thread so a big one never holds up the controls. */
        private void fileLoop() {
            boolean reported = false;
            while (running) {
                try {
                    PhoneFiles.receive(api, PhoneFiles.folder(), listener::onFileReceived);
                    reported = false;
                } catch (InterruptedException e) {
                    return;
                } catch (java.io.IOException e) {
                    // a phone out of reach is already reported by the command loop
                    if (!reported && e instanceof java.nio.file.FileSystemException) {
                        reported = true;
                        listener.onNote("Could not save a file from the phone: " + e.getMessage());
                    }
                } catch (RuntimeException e) {
                    // an answer that makes no sense: try again later
                }
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }

        void begin() {
            fileThread = new Thread(this::fileLoop, "Caster files");
            fileThread.setDaemon(true);
            fileThread.start();
            focusWatcher = TextFocusWatcher.start(focused -> {
                JsonObject o = new JsonObject();
                o.addProperty("type", "text_focus");
                o.addProperty("focused", focused);
                try {
                    this.api.postJson("/api/pc-remote/data", o.toString(), 3000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (java.io.IOException e) {
                    // phone out of reach: the next focus change is sent again
                }
            });
            try {
                udp = new UdpInputServer(input, settings.key, InetAddress.getByName(api.host));
                udpPort = udp.start();
            } catch (Exception e) {
                udp = null;
                listener.onNote("Fast mouse input is not available: " + e.getClass().getSimpleName());
            }
            daemon("Caster stats", stats);
            daemon("Caster screen", frames);
            daemon("Caster tools data", toolsPusher);
            daemon("Caster microphone", mic);
            daemon("Caster commands", this::commandLoop);
        }

        void end(boolean bye) {
            running = false;
            if (fileThread != null) {
                fileThread.interrupt();
            }
            if (focusWatcher != null) {
                focusWatcher.stop();
            }
            stats.stop();
            frames.stop();
            toolsPusher.stop();
            mic.stop();
            if (udp != null) {
                udp.stop();
            }
            input.releaseGamepad(); // no key may stay down once the phone is gone
            if (bye) {
                try {
                    api.get(eventsPath() + "&bye=1", 1000);
                } catch (Exception ignored) {
                    // phone gone already
                }
            }
        }

        /** The phone asks this before it sends mouse input over UDP: 1 = packets reach this PC, 0 = they do not (yet). */
        private boolean udpWorks() {
            UdpInputServer u = udp;
            return u != null && u.receivedWithin(UDP_ALIVE_MS);
        }

        private String eventsPath() {
            return "/api/pc-remote/events?id=" + CasterApi.enc(settings.clientId)
                    + "&name=" + CasterApi.enc(hostName) + "&os=" + CasterApi.enc(osName())
                    + "&udp=" + (udpWorks() ? "1" : "0")
                    + "&gp=1"; // this PC app understands the phone's game controller
        }

        private void commandLoop() {
            String phone = settings.phoneName == null ? "phone" : settings.phoneName;
            int failures = 0;
            boolean up = false; // "Connected" is announced when the link comes up, not on every poll
            boolean paused = false; // the phone pressed Disconnect; keep asking, so it can reconnect
            while (running) {
                try {
                    CasterApi.Result r = api.get(eventsPath() + (resume ? "&resume=1" : ""), 12_000);
                    if (!running) {
                        return; // disconnected while the request was waiting
                    }
                    if (r.status() == 401) {
                        settings.key = null;
                        settings.save();
                        running = false;
                        listener.onStatus("The phone forgot this PC. Pair again.", false);
                        end(false);
                        return;
                    }
                    if (!r.ok()) {
                        throw new java.io.IOException("HTTP " + r.status()); // handled like a lost connection
                    }
                    failures = 0;
                    resume = false;
                    JsonObject o = r.json();
                    if (o.has("paused") && o.get("paused").getAsBoolean()) {
                        if (!paused) {
                            paused = true;
                            up = false;
                            listener.onStatus("Disconnected by the phone. Reconnect from Caster on your phone.", false);
                        }
                        Thread.sleep(300);
                        continue;
                    }
                    paused = false;
                    if (!up) {
                        up = true;
                        listener.onStatus("Connected · " + phone, true);
                    }
                    if (o.has("commands") && o.get("commands").isJsonArray()) {
                        int n = 0;
                        for (JsonElement c : o.getAsJsonArray("commands")) {
                            if (c.isJsonPrimitive()) {
                                input.execute(c.getAsString());
                                n++;
                            }
                        }
                        if (n > 0) {
                            commandCount += n;
                            listener.onCommandCount(commandCount);
                        }
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    if (!running) {
                        return;
                    }
                    failures++;
                    if (up || failures == 1) {
                        up = false;
                        listener.onStatus("Reconnecting · " + phone, false);
                    }
                    try {
                        Thread.sleep(600);
                    } catch (InterruptedException ie) {
                        return;
                    }
                    if (failures == 25) { // ~15 s without the phone: its address may have changed
                        failures = 0;
                        rediscover();
                    }
                }
            }
        }

        /** Looks for the same phone (same key) at another address. */
        private void rediscover() {
            for (CasterDiscovery.Found f : CasterDiscovery.scan(settings.phonePort)) {
                if (!running) {
                    return;
                }
                if (f.host().equals(api.host)) {
                    continue;
                }
                try {
                    CasterApi candidate = new CasterApi(f.host(), f.port(), settings.key);
                    if (candidate.get("/api/pc-remote/stats", 2000).ok()) {
                        settings.phoneHost = f.host();
                        settings.phonePort = f.port();
                        settings.save();
                        api = candidate;
                        CasterClient.this.api = candidate; // clipboard, files and command output use this one
                        if (udp != null) {
                            udp.stop();
                        }
                        udp = new UdpInputServer(input, settings.key, InetAddress.getByName(f.host()));
                        udpPort = udp.start();
                        return;
                    }
                } catch (Exception ignored) {
                    // not our phone
                }
            }
        }
    }

    // ---- clipboard and files ----

    public boolean sendClipboard(String text) {
        CasterApi a = api;
        if (a == null || text == null || text.isEmpty()) {
            return false;
        }
        try {
            JsonObject o = new JsonObject();
            o.addProperty("text", text);
            return a.postJson("/api/clipboard", o.toString(), 4000).ok();
        } catch (Exception e) {
            return false;
        }
    }

    /** The text last copied on the phone, or null. */
    public String fetchClipboard() {
        CasterApi a = api;
        if (a == null) {
            return null;
        }
        try {
            CasterApi.Result r = a.get("/api/clipboard", 4000);
            return r.ok() ? text(r.json(), "text") : null;
        } catch (Exception e) {
            return null;
        }
    }

    public boolean sendFile(File file) {
        CasterApi a = api;
        if (a == null || file == null || !file.isFile()) {
            return false;
        }
        try {
            return a.postFile("/api/upload?name=" + CasterApi.enc(file.getName()), file.toPath(), 120_000).ok();
        } catch (Exception e) {
            return false;
        }
    }

    // ---- helpers ----

    private static String text(JsonObject o, String k) {
        try {
            return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String osName() {
        return switch (OperatingSystem.current()) {
            case WINDOWS -> "windows";
            case MAC -> "darwin";
            default -> "linux";
        };
    }

    private static String localHostName() {
        try {
            String n = InetAddress.getLocalHost().getHostName();
            if (n != null && !n.isBlank()) {
                return n;
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "PC";
    }

    private static Thread daemon(String name, Runnable r) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
        return t;
    }
}
