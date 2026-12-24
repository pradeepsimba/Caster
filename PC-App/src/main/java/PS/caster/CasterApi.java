package PS.caster;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** The phone's HTTP side ("LocalMediaServer" in the Caster app) as seen from the PC. */
final class CasterApi {

    /** Status code and body of an answer. */
    record Result(int status, byte[] body) {
        boolean ok() {
            return status >= 200 && status < 300;
        }

        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        JsonObject json() {
            try {
                var e = JsonParser.parseString(text());
                return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
            } catch (RuntimeException ex) {
                return new JsonObject();
            }
        }
    }

    // HTTP/1.1 only: the phone's server does not speak the h2c upgrade that Java would otherwise attempt on http://
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    final String host;
    final int port;
    private volatile String key;

    CasterApi(String host, int port, String key) {
        this.host = host;
        this.port = port;
        this.key = key;
    }

    void setKey(String key) {
        this.key = key;
    }

    String base() {
        return "http://" + (host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host) + ":" + port;
    }

    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private HttpRequest.Builder request(String pathAndQuery, int timeoutMs) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + pathAndQuery))
                .timeout(Duration.ofMillis(timeoutMs));
        String k = key;
        if (k != null && !k.isBlank()) {
            b.header("X-Caster-Key", k);
        }
        return b;
    }

    Result get(String pathAndQuery, int timeoutMs) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = HTTP.send(request(pathAndQuery, timeoutMs).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        return new Result(r.statusCode(), r.body());
    }

    Result post(String pathAndQuery, String contentType, byte[] body, int timeoutMs) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = HTTP.send(
                request(pathAndQuery, timeoutMs).header("Content-Type", contentType)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        return new Result(r.statusCode(), r.body());
    }

    Result postFile(String pathAndQuery, java.nio.file.Path file, int timeoutMs) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = HTTP.send(
                request(pathAndQuery, timeoutMs).header("Content-Type", "application/octet-stream")
                        .POST(HttpRequest.BodyPublishers.ofFile(file)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        return new Result(r.statusCode(), r.body());
    }

    /** Saves the answer's body to {@code dest}; returns the status code. */
    int download(String pathAndQuery, java.nio.file.Path dest) throws IOException, InterruptedException {
        HttpResponse<java.nio.file.Path> r = HTTP.send(request(pathAndQuery, 30_000).GET().build(),
                HttpResponse.BodyHandlers.ofFile(dest));
        return r.statusCode();
    }

    Result postJson(String pathAndQuery, String json, int timeoutMs) throws IOException, InterruptedException {
        return post(pathAndQuery, "application/json", json.getBytes(StandardCharsets.UTF_8), timeoutMs);
    }

    /**
     * True if something speaks TLS at host:port. Used only to explain "the phone is set to HTTPS": nothing secret is
     * sent, and the certificate is not checked because nothing is trusted from the answer except that it answered.
     */
    static boolean answersHttps(String host, int port) {
        try {
            javax.net.ssl.SSLContext ctx = javax.net.ssl.SSLContext.getInstance("TLS");
            ctx.init(null, new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) { }

                public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) { }

                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            }}, null);
            try (javax.net.ssl.SSLSocket s = (javax.net.ssl.SSLSocket) ctx.getSocketFactory().createSocket()) {
                s.connect(new java.net.InetSocketAddress(host, port), 1500);
                s.setSoTimeout(1500);
                s.startHandshake();
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /** The phone's name if a Caster phone answers at host:port, else null. */
    static String ping(String host, int port, int timeoutMs) {
        try {
            Result r = new CasterApi(host, port, null).get("/api/pc-remote/ping", timeoutMs);
            if (!r.ok()) {
                return null;
            }
            JsonObject o = r.json();
            if (o.has("app") && "caster".equals(o.get("app").getAsString())
                    && o.has("pcRemote") && o.get("pcRemote").getAsBoolean()) {
                return o.has("name") ? o.get("name").getAsString() : "Phone";
            }
        } catch (Exception ignored) {
            // nobody there
        }
        return null;
    }
}
