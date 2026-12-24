package PS.caster;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Low-latency input path of the Caster phone app: once it knows this PC it sends mouse moves, clicks and wheel
 * ticks as small UDP packets (port 45777) and does not use the command channel for them.
 *
 * <p>Packet: {@code C5 ver type payload...}, little-endian, followed by an 8 byte truncated HMAC-SHA256 tag
 * (key = the pairing key, UTF-8) over everything before it. Packets with a wrong tag, from another address,
 * or in the old unauthenticated version are dropped.
 */
final class UdpInputServer {
    static final int DEFAULT_PORT = 45777;
    private static final int MAGIC = 0xC5;
    private static final int VERSION_AUTH = 0x02;
    private static final int TAG_LEN = 8;

    /** The mouse actions a packet can ask for ({@link InputExecutor} in the program, a recorder in tests). */
    interface Pointer {
        void move(int dx, int dy);

        void click(int button);

        void button(int button, boolean down);

        void scroll(int wheel);

        /** The whole state of the phone's game controller (see {@link Gamepad}); sticks are -127..127. */
        default void gamepad(int seq, int buttons, int lx, int ly, int rx, int ry) { }
    }

    private final Pointer input;
    private final byte[] key;
    private final InetAddress allowed;
    private volatile DatagramSocket socket;
    private Thread thread;
    /** When the last correctly signed packet arrived (0 = none yet). */
    private volatile long lastValidMs;

    /**
     * True if a correctly signed packet came in during the last {@code windowMs}. The PC tells the phone this with
     * every poll: a firewall that eats UDP silently would otherwise leave the phone's mouse dead, because UDP has
     * no delivery confirmation. Without it the phone sends the same input over the normal channel instead.
     */
    boolean receivedWithin(long windowMs) {
        long t = lastValidMs;
        return t != 0 && System.currentTimeMillis() - t <= windowMs;
    }

    UdpInputServer(Pointer input, String key, InetAddress allowedAddress) {
        this.input = input;
        this.key = key.getBytes(StandardCharsets.UTF_8);
        this.allowed = allowedAddress;
    }

    int start() throws Exception {
        DatagramSocket s;
        try {
            // No SO_REUSEADDR: UDP has no waiting time after a close, and with it a second program (or a second
            // copy of this one) could bind the same port and take the phone's packets. If the port is busy this copy
            // uses another one, and the poll's udp=0 sends the phone's input over the normal channel instead.
            s = new DatagramSocket(null);
            s.bind(new InetSocketAddress(DEFAULT_PORT));
        } catch (Exception busy) {
            s = new DatagramSocket(0);
        }
        s.setSoTimeout(500);
        socket = s;
        thread = new Thread(this::serve, "Caster UDP input");
        thread.setDaemon(true);
        thread.start();
        return s.getLocalPort();
    }

    void stop() {
        DatagramSocket s = socket;
        socket = null;
        if (s != null) {
            s.close();
        }
    }

    private void serve() {
        byte[] buf = new byte[64];
        DatagramSocket s;
        while ((s = socket) != null) {
            DatagramPacket p = new DatagramPacket(buf, buf.length);
            try {
                s.receive(p);
            } catch (java.net.SocketTimeoutException timeout) {
                continue;
            } catch (Exception closed) {
                break;
            }
            if (allowed != null && !allowed.equals(p.getAddress())) {
                continue;
            }
            try {
                handle(Arrays.copyOf(p.getData(), p.getLength()));
            } catch (RuntimeException ignored) {
                // a bad packet must not end the receiver
            }
        }
    }

    /** Verifies and executes one datagram. Returns false if it was dropped. */
    boolean handle(byte[] data) {
        if (data.length < 3 + TAG_LEN || (data[0] & 0xFF) != MAGIC || (data[1] & 0xFF) != VERSION_AUTH) {
            return false;
        }
        byte[] body = Arrays.copyOf(data, data.length - TAG_LEN);
        byte[] tag = Arrays.copyOfRange(data, data.length - TAG_LEN, data.length);
        if (!MessageDigest.isEqual(tag, tag(body))) {
            return false;
        }
        lastValidMs = System.currentTimeMillis(); // any signed packet counts, also the phone's silent probes
        ByteBuffer b = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
        int type = body[2];
        switch (type) {
            case 1 -> {
                if (body.length < 7) return false;
                int dx = b.getShort(3);
                int dy = b.getShort(5);
                input.move(dx, dy);
            }
            case 2 -> {
                if (body.length < 4) return false;
                input.click(body[3] & 0xFF);
            }
            case 3 -> {
                if (body.length < 5) return false;
                input.scroll(b.getShort(3));
            }
            case 4 -> {
                if (body.length < 4) return false;
                input.button(body[3] & 0xFF, true);
            }
            case 5 -> {
                if (body.length < 4) return false;
                input.button(body[3] & 0xFF, false);
            }
            case 6 -> {
                // seq u16, buttons u16, then the four sticks as signed bytes: lx ly rx ry
                if (body.length < 11) return false;
                input.gamepad(b.getShort(3) & 0xFFFF, b.getShort(5) & 0xFFFF, body[7], body[8], body[9], body[10]);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private byte[] tag(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Arrays.copyOf(mac.doFinal(body), TAG_LEN);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Builds a signed packet (used by the tests). */
    static byte[] sign(byte[] key, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] t = mac.doFinal(body);
            byte[] out = Arrays.copyOf(body, body.length + TAG_LEN);
            System.arraycopy(t, 0, out, body.length, TAG_LEN);
            return out;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
