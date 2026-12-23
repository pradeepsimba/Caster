package PS.remotecontrolpc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The pairing PIN that a phone must present before the PC accepts any command from it.
 * It is shown in the main window and encoded in the QR codes. After {@link #MAX_FAILURES}
 * wrong attempts a new PIN is generated, so guessing the 6 digits is not practical.
 */
public final class PairingPin {
    public static final int MAX_FAILURES = 5;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicInteger failures = new AtomicInteger();
    private static volatile String pin = generate();
    private static volatile Consumer<String> rotationListener;

    private PairingPin() {}

    public enum Result { OK, WRONG, WRONG_AND_ROTATED }

    private static String generate() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    public static String get() {
        return pin;
    }

    /** Called (on any thread) with the new PIN whenever it was replaced after too many wrong tries. */
    public static void setRotationListener(Consumer<String> listener) {
        rotationListener = listener;
    }

    public static Result verify(String candidate) {
        byte[] expected = pin.getBytes(StandardCharsets.UTF_8);
        byte[] given = (candidate == null ? "" : candidate).getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(expected, given)) {
            failures.set(0);
            return Result.OK;
        }
        if (failures.incrementAndGet() >= MAX_FAILURES) {
            failures.set(0);
            pin = generate();
            Consumer<String> listener = rotationListener;
            if (listener != null) listener.accept(pin);
            return Result.WRONG_AND_ROTATED;
        }
        return Result.WRONG;
    }
}
