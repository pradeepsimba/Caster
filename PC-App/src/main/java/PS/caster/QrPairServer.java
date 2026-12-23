package PS.caster;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * "Scan the QR code on the PC": the phone reads {@code caster-pc://pair?...&host=&port=&secret=}, then calls
 * {@code /pair} here with its own address and access key. The secret in the QR code proves the phone really saw
 * the screen of this PC; it changes after every successful pairing.
 */
final class QrPairServer {

    interface Handler {
        void paired(String phoneName, String phoneBaseUrl, String key);

        /** A phone tried to pair but this PC app cannot work with it (e.g. an https:// address). */
        default void rejected(String why) { }
    }

    private final Handler handler;
    private final SecureRandom random = new SecureRandom();
    private volatile String secret = newSecret();
    private HttpServer server;
    private int failures;

    QrPairServer(Handler handler) {
        this.handler = handler;
    }

    private String newSecret() {
        byte[] b = new byte[12];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    int start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/pair", this::onPair);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "Caster QR pairing");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        return server.getAddress().getPort();
    }

    void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    int port() {
        return server == null ? 0 : server.getAddress().getPort();
    }

    /** {@code hosts}: one address, or several separated by commas (the phone uses the first one that answers). */
    String uri(String id, String name, String hosts) {
        return "caster-pc://pair?id=" + enc(id) + "&name=" + enc(name) + "&host=" + enc(hosts)
                + "&port=" + port() + "&secret=" + enc(secret);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static Map<String, String> query(HttpExchange x) {
        Map<String, String> m = new HashMap<>();
        String q = x.getRequestURI().getRawQuery();
        if (q != null) {
            for (String part : q.split("&")) {
                int eq = part.indexOf('=');
                if (eq > 0) {
                    m.put(part.substring(0, eq), URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
                }
            }
        }
        return m;
    }

    private void reply(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) {
            x.getResponseBody().write(b);
        }
        x.close();
    }

    private void onPair(HttpExchange x) throws IOException {
        try {
            Map<String, String> q = query(x);
            String given = q.getOrDefault("secret", "");
            boolean ok = MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8));
            if (!ok) {
                synchronized (this) {
                    if (++failures >= 5) { // someone is guessing: the QR code on screen gets a new secret
                        secret = newSecret();
                        failures = 0;
                    }
                }
                reply(x, 401, "");
                return;
            }
            String key = q.getOrDefault("key", "");
            String server = q.getOrDefault("server", "");
            String phone = q.getOrDefault("phone", "Phone");
            URI u;
            try {
                u = new URI(server);
            } catch (Exception e) {
                u = null;
            }
            if (u != null && "https".equalsIgnoreCase(u.getScheme())) {
                handler.rejected("The phone is set to HTTPS, which this PC app does not support. Turn off HTTPS in Caster's sharing settings.");
                reply(x, 400, "");
                return;
            }
            if (!key.matches("[A-Za-z0-9]{8,128}") || u == null || u.getHost() == null || !"http".equalsIgnoreCase(u.getScheme())) {
                reply(x, 400, "");
                return;
            }
            secret = newSecret();
            reply(x, 200, "{\"status\":\"connected\"}");
            handler.paired(phone.length() > 60 ? phone.substring(0, 60) : phone, server, key);
        } finally {
            x.close();
        }
    }
}
