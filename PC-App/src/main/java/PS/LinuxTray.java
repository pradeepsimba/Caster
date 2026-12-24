package PS;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The top-bar icon on Linux. Java's own tray can only show a small stretched picture and a plain popup, so a helper
 * process (caster-tray.py) puts up a native app indicator instead and reports which menu entry was chosen.
 */
final class LinuxTray {

    private final Process helper;

    private LinuxTray(Process helper) {
        this.helper = helper;
    }

    /** Null when this desktop cannot do it (no Python 3 or no app indicator library). */
    static LinuxTray start(Runnable open, Runnable quit) {
        Process process = null;
        try {
            Path dir = Files.createTempDirectory("caster-tray");
            dir.toFile().deleteOnExit();
            Path script = extract(dir, "/PS/tray/caster-tray.py", "caster-tray.py");
            // the app's own icon, under the name the helper asks for
            extract(dir, "/Caster.png", "caster-tray.png");
            process = new ProcessBuilder("python3", "-I", script.toString(), dir.toString())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            BufferedReader out = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            CompletableFuture<Boolean> ready = new CompletableFuture<>();
            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = out.readLine()) != null) {
                        switch (line) {
                            case "ready" -> ready.complete(true);
                            case "open" -> open.run();
                            case "quit" -> quit.run();
                            default -> { }
                        }
                    }
                } catch (IOException ignored) {
                }
                ready.complete(false);
            }, "caster-tray");
            reader.setDaemon(true);
            reader.start();
            if (ready.get(5, TimeUnit.SECONDS)) {
                return new LinuxTray(process);
            }
        } catch (Exception e) {
            System.out.println("Caster: no app indicator: " + e);
        }
        if (process != null) {
            process.destroy();
        }
        return null;
    }

    void stop() {
        helper.destroy();
    }

    private static Path extract(Path dir, String resource, String name) throws IOException {
        Path file = dir.resolve(name);
        try (InputStream in = LinuxTray.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("missing resource " + resource);
            }
            Files.copy(in, file);
        }
        file.toFile().deleteOnExit();
        return file;
    }
}
