package PS.remotecontrolpc;

import javafx.scene.image.Image;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class PhoneScreenStream {
    private static final int MAX_FRAME = 16 * 1024 * 1024;
    private static final Pattern STREAM_PATH = Pattern.compile(
            "id=[\"']stream[\"']\\s+src=[\"']/?([a-z0-9]+\\.mjpeg)[\"']", Pattern.CASE_INSENSITIVE);
    private final URI origin;
    private final String pin;
    private volatile boolean closed;
    private volatile HttpURLConnection active;

    PhoneScreenStream(URI origin, String pin) {
        this.origin = origin;
        this.pin = pin;
    }

    boolean isClosed() {
        return closed;
    }

    void close() {
        closed = true;
        HttpURLConnection connection = active;
        if (connection != null) {
            // A blocked reader can take time to release the connection.
            Thread cleanup = new Thread(connection::disconnect, "PCOID stream cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
        }
    }

    void read(Consumer<Image> onFrame) throws IOException {
        String path = discoverStream();
        HttpURLConnection connection = open(origin.resolve(path));
        try (var input = new BufferedInputStream(connection.getInputStream())) {
            String type = connection.getContentType();
            if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("multipart/x-mixed-replace")) {
                throw new IOException("The phone did not return a screen stream");
            }
            while (!closed) {
                Image frame = readFrame(input);
                if (frame == null) {
                    throw new EOFException("Screen stream ended");
                }
                onFrame.accept(frame);
            }
        } finally {
            connection.disconnect();
        }
    }

    private String discoverStream() throws IOException {
        HttpURLConnection connection = open(pin.isEmpty() ? origin : origin.resolve("/?pin=" + pin));
        try (var input = connection.getInputStream()) {
            String html = new String(input.readNBytes(64 * 1024), StandardCharsets.UTF_8);
            var match = STREAM_PATH.matcher(html);
            if (!match.find()) {
                throw new IOException(pin.isEmpty() ? "Enter the screen-sharing PIN"
                        : "PIN rejected or screen sharing is unavailable");
            }
            return match.group(1);
        } finally {
            connection.disconnect();
        }
    }

    private HttpURLConnection open(URI uri) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(5000);
        active = connection;
        if (closed) {
            connection.disconnect();
            throw new IOException("Screen viewer closed");
        }
        return connection;
    }

    static Image readFrame(InputStream input) throws IOException {
        String line;
        do {
            line = readLine(input);
            if (line == null) return null;
        } while (line.isEmpty());
        if (!line.startsWith("--")) throw new IOException("Invalid screen stream boundary");
        if (line.endsWith("--")) return null;

        int length = -1;
        while ((line = readLine(input)) != null && !line.isEmpty()) {
            if (line.regionMatches(true, 0, "Content-Length:", 0, 15)) {
                try {
                    length = Integer.parseInt(line.substring(15).strip());
                } catch (NumberFormatException e) {
                    throw new IOException("Invalid screen frame size", e);
                }
            }
        }
        if (length <= 0 || length > MAX_FRAME) throw new IOException("Invalid screen frame size");
        byte[] jpeg = input.readNBytes(length);
        if (jpeg.length != length) throw new EOFException("Screen frame ended early");
        Image frame = new Image(new ByteArrayInputStream(jpeg));
        if (frame.isError()) throw new IOException("Could not decode screen frame", frame.getException());
        return frame;
    }

    private static String readLine(InputStream input) throws IOException {
        var bytes = new ByteArrayOutputStream();
        for (int ch; (ch = input.read()) != -1; ) {
            if (ch == '\n') return bytes.toString(StandardCharsets.US_ASCII).stripTrailing();
            if (bytes.size() >= 4096) throw new IOException("Screen stream header is too long");
            bytes.write(ch);
        }
        return null;
    }
}
