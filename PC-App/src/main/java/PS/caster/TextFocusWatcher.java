package PS.caster;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Tells when a text field gets or loses the keyboard focus on this PC, so the phone can open its keyboard. Java cannot
 * see other programs' fields, so a helper script asks the desktop's accessibility service: text-focus.py (AT-SPI) on
 * Linux, text-focus.ps1 (UI Automation) on Windows. Not available on macOS.
 */
final class TextFocusWatcher {

    private final Process helper;

    private TextFocusWatcher(Process helper) {
        this.helper = helper;
    }

    /** Null where this cannot be watched. */
    static TextFocusWatcher start(Consumer<Boolean> changed) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        boolean windows = os.startsWith("windows");
        if (java.awt.GraphicsEnvironment.isHeadless() || !windows && !os.startsWith("linux")) {
            return null;
        }
        String name = windows ? "text-focus.ps1" : "text-focus.py";
        try {
            Path script = Files.createTempFile("caster-", "-" + name);
            script.toFile().deleteOnExit();
            try (InputStream in = TextFocusWatcher.class.getResourceAsStream("/PS/caster/" + name)) {
                Files.copy(in, script, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            List<String> command = windows
                    ? List.of("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString())
                    : List.of("python3", "-I", script.toString());
            Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            Thread reader = new Thread(() -> {
                try (BufferedReader out = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = out.readLine()) != null) {
                        if (line.equals("1") || line.equals("0")) {
                            changed.accept(line.equals("1"));
                        }
                    }
                } catch (IOException ignored) {
                    // the helper was stopped
                }
            }, "Caster text focus");
            reader.setDaemon(true);
            reader.start();
            return new TextFocusWatcher(process);
        } catch (IOException e) {
            System.out.println("Caster: cannot watch for text fields: " + e.getMessage());
            return null;
        }
    }

    /** Closing its input asks the helper to tidy up and leave; it is killed if it does not. */
    void stop() {
        try {
            helper.getOutputStream().close();
            if (!helper.waitFor(1, TimeUnit.SECONDS)) {
                helper.destroy();
            }
        } catch (IOException e) {
            helper.destroy();
        } catch (InterruptedException e) {
            helper.destroy();
            Thread.currentThread().interrupt();
        }
    }
}
