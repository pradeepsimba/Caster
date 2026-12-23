package PS.remotecontrolpc;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

/**
 * A server socket whose accept() only returns clients that sent the correct pairing PIN.
 *
 * Handshake, on the raw socket before any Java object stream exists:
 * <pre>
 *   phone -> PC : "PCOID-AUTH &lt;pin&gt;\n"
 *   PC -> phone : "OK\n"  (then the normal object-stream handshake) or "NO\n" and the socket is closed
 * </pre>
 * Clients that don't speak this (old app versions, port scanners) are dropped after a few seconds.
 */
final class PairingServerSocket extends ServerSocket {
    private static final int HANDSHAKE_TIMEOUT_MS = 5000;
    private static final int MAX_LINE = 64;
    private static final String PREFIX = "PCOID-AUTH ";

    PairingServerSocket(int port) throws IOException {
        super(port);
    }

    @Override
    public Socket accept() throws IOException {
        while (true) {
            Socket candidate = super.accept();   // throws when the server socket is closed
            try {
                if (authenticate(candidate)) return candidate;
            } catch (IOException | RuntimeException ignored) {
                // timeout, reset or garbage: treat as a failed attempt
            }
            try {
                candidate.close();
            } catch (IOException ignored) {
            }
            if (isClosed()) throw new SocketException("Socket closed");
        }
    }

    private boolean authenticate(Socket socket) throws IOException {
        socket.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
        InputStream in = socket.getInputStream();
        StringBuilder line = new StringBuilder();
        int b;
        // one byte at a time: nothing past the newline may be consumed
        while ((b = in.read()) != -1 && b != '\n' && line.length() < MAX_LINE) {
            line.append((char) b);
        }
        String text = line.toString().trim();
        boolean ok = text.startsWith(PREFIX)
                && PairingPin.verify(text.substring(PREFIX.length()).trim()) == PairingPin.Result.OK;
        OutputStream out = socket.getOutputStream();
        out.write((ok ? "OK\n" : "NO\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        socket.setSoTimeout(0);
        return ok;
    }
}
