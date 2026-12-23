package PS.caster;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** A stand-in for the Caster phone's HTTP server, written from LocalMediaServer.kt (the routes the PC app uses). */
final class FakePhone implements AutoCloseable {
    static final String KEY = "0123456789abcdef0123456789abcdef";
    static final String CODE = "123456";

    final HttpServer server;
    final int port;
    /** Commands the "phone user" wants the PC to run. */
    final BlockingQueue<String> commands = new LinkedBlockingQueue<>();
    final List<String> dataPosts = new CopyOnWriteArrayList<>();
    final List<String> statsPosts = new CopyOnWriteArrayList<>();
    final List<byte[]> frames = new CopyOnWriteArrayList<>();
    final AtomicInteger eventsCalls = new AtomicInteger();
    final AtomicInteger pairStatusCalls = new AtomicInteger();
    final List<String> clipboardPosts = new CopyOnWriteArrayList<>();
    final List<String> uploads = new CopyOnWriteArrayList<>();
    volatile String screenSource = "screen";
    volatile boolean liveViewOn = true;
    volatile boolean wantTasks = true;
    volatile boolean wantApps = true;
    volatile boolean denyPairing;
    volatile boolean revokeKey;
    volatile String lastEventsQuery = "";
    volatile String phoneClipboard = "from phone";
    final BlockingQueue<byte[]> audio = new LinkedBlockingQueue<>();
    final AtomicInteger audioCalls = new AtomicInteger();

    FakePhone() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/api/pc-remote/ping", x -> json(x, 200, "{\"app\":\"caster\",\"name\":\"Fake Phone\",\"pcRemote\":true}"));
        server.createContext("/api/pc-remote/pair/code", x -> {
            if (query(x, "code").equals(CODE)) {
                json(x, 200, "{\"status\":\"approved\",\"key\":\"" + KEY + "\"}");
            } else {
                json(x, 401, "{\"error\":\"invalid_code\"}");
            }
        });
        server.createContext("/api/pc-remote/pair/status", x -> {
            int n = pairStatusCalls.incrementAndGet();
            if (denyPairing) {
                json(x, 200, "{\"status\":\"denied\"}");
            } else if (n < 2) {
                json(x, 200, "{\"status\":\"pending\"}");
            } else {
                json(x, 200, "{\"status\":\"approved\",\"key\":\"" + KEY + "\"}");
            }
        });
        server.createContext("/api/pc-remote/pair", x -> json(x, 200, "{\"status\":\"pending\",\"id\":\"" + query(x, "id") + "\"}"));
        server.createContext("/api/pc-remote/events", x -> {
            if (!authorized(x)) return;
            lastEventsQuery = x.getRequestURI().getRawQuery();
            eventsCalls.incrementAndGet();
            if (query(x, "bye").equals("1")) {
                json(x, 200, "{\"commands\":[]}");
                return;
            }
            StringBuilder sb = new StringBuilder("{\"commands\":[");
            try {
                String first = commands.poll(700, TimeUnit.MILLISECONDS);
                boolean any = false;
                for (String c = first; c != null; c = commands.poll()) {
                    sb.append(any ? "," : "").append(quote(c));
                    any = true;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            json(x, 200, sb.append("]}").toString());
        });
        server.createContext("/api/pc-remote/screen", x -> {
            if (!authorized(x)) return;
            if (x.getRequestMethod().equals("POST")) {
                frames.add(x.getRequestBody().readAllBytes());
            }
            json(x, 200, "{\"active\":" + liveViewOn + ",\"config\":{\"max_width\":320,\"quality\":50,\"fps\":30,\"fmt\":\"WEBP\",\"monitor\":1,\"src\":\"" + screenSource + "\"}}");
        });
        server.createContext("/api/pc-remote/stats", x -> {
            if (!authorized(x)) return;
            if (x.getRequestMethod().equals("POST")) {
                statsPosts.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            }
            json(x, 200, "{\"ok\":true}");
        });
        server.createContext("/api/pc-remote/audio", x -> {
            if (!authorized(x)) return;
            audioCalls.incrementAndGet();
            byte[] pcm = audio.poll();
            byte[] b = pcm == null ? new byte[0] : pcm;
            x.sendResponseHeaders(200, b.length == 0 ? -1 : b.length);
            if (b.length > 0) x.getResponseBody().write(b);
            x.close();
        });
        server.createContext("/api/pc-remote/features", x -> {
            if (!authorized(x)) return;
            json(x, 200, "{\"tasks\":" + wantTasks + ",\"apps\":" + wantApps + "}");
        });
        server.createContext("/api/pc-remote/data", x -> {
            if (!authorized(x)) return;
            dataPosts.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            json(x, 200, "{\"ok\":true}");
        });
        server.createContext("/api/clipboard", x -> {
            if (!authorized(x)) return;
            if (x.getRequestMethod().equals("POST")) {
                clipboardPosts.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                json(x, 200, "{\"ok\":true}");
            } else {
                json(x, 200, "{\"text\":\"" + phoneClipboard + "\",\"source\":\"x\",\"ts\":1}");
            }
        });
        server.createContext("/api/upload", x -> {
            if (!authorized(x)) return;
            byte[] body = x.getRequestBody().readAllBytes();
            uploads.add(query(x, "name") + ":" + body.length);
            json(x, 200, "{\"ok\":true,\"fileName\":\"" + query(x, "name") + "\"}");
        });
        server.start();
    }

    private boolean authorized(HttpExchange x) throws IOException {
        String k = x.getRequestHeaders().getFirst("X-Caster-Key");
        if (revokeKey || !KEY.equals(k)) {
            x.getRequestBody().readAllBytes();
            json(x, 401, "{\"error\":\"unauthorized\"}");
            return false;
        }
        return true;
    }

    static String query(HttpExchange x, String name) {
        String q = x.getRequestURI().getRawQuery();
        if (q == null) return "";
        for (String part : q.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(name)) {
                return java.net.URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    static String quote(String s) {
        return new com.google.gson.Gson().toJson(s);
    }

    private static void json(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
