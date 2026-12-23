package PS.platform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Tiny helper to run external commands without ever throwing: a missing tool, a timeout or a non-zero
 * exit code simply reports failure so that the caller can try the next alternative.
 */
final class Cmd {
    private static final long DEFAULT_TIMEOUT_SECONDS = 10;

    /**
     * Runs slow work (command line tools can take 100 ms or more, macOS may wait for a permission prompt, the first
     * Windows brightness change queries WMI for seconds) off the thread that reads the phone's messages. One
     * thread, so presses are executed in the order they were sent.
     */
    private static final ExecutorService ACTIONS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Caster system actions");
        t.setDaemon(true);
        return t;
    });

    static void async(Runnable action) {
        ACTIONS.execute(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                System.out.println("Caster: system action failed: " + t);
            }
        });
    }

    private Cmd() {}

    private static ProcessBuilder builder(String... command) {
        ProcessBuilder pb = new ProcessBuilder(command);
        // always "0.5", never "0,5": the process list is parsed as numbers
        pb.environment().put("LC_NUMERIC", "C");
        return pb;
    }

    /** Starts a command and does not wait for it (like Runtime.exec). Returns false if it could not start. */
    static boolean spawn(String... command) {
        try {
            Process p = builder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            p.getOutputStream().close();
            return true;
        } catch (IOException e) {
            System.out.println("Caster: cannot start " + command[0] + ": " + e.getMessage());
            return false;
        }
    }

    /** Runs a command and waits for it. True only if it started and exited with code 0. */
    static boolean runOk(String... command) {
        try {
            Process p = builder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            p.getOutputStream().close();
            if (!p.waitFor(DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false; // tool not installed
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Tries the alternatives in order and stops at the first one that works. Logs once if none does. */
    static boolean firstOk(String action, String[]... alternatives) {
        for (String[] command : alternatives) {
            if (runOk(command)) {
                return true;
            }
        }
        System.out.println("Caster: '" + action + "' is not available here (tried "
                + alternatives.length + " way(s), e.g. " + alternatives[0][0] + ").");
        return false;
    }

    /** Standard output of a command that exited with code 0, otherwise null. */
    static String output(String... command) {
        try {
            Process p = builder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            p.getOutputStream().close();
            String out;
            try (InputStream in = p.getInputStream()) {
                out = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            if (!p.waitFor(DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            return p.exitValue() == 0 ? out : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    static String[] of(String... command) {
        return command;
    }
}
