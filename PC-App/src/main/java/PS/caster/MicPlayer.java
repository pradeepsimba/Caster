package PS.caster;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.function.Supplier;

/**
 * Plays the phone's microphone on this PC: the phone collects 16 kHz mono 16-bit PCM and hands it out on
 * {@code GET /api/pc-remote/audio}. While nothing arrives this asks once a second; while sound is flowing, every
 * 80 ms. The speaker is opened on the first sound and released after a few quiet seconds.
 */
final class MicPlayer implements Runnable {
    static final AudioFormat FORMAT = new AudioFormat(16_000f, 16, 1, true, false);

    private final Supplier<CasterApi> api;
    private final java.util.function.Consumer<String> note;
    private volatile boolean running = true;
    private SourceDataLine line;

    MicPlayer(Supplier<CasterApi> api, java.util.function.Consumer<String> note) {
        this.api = api;
        this.note = note;
    }

    void stop() {
        running = false;
    }

    @Override
    public void run() {
        long lastSound = 0;
        try {
            while (running) {
                CasterApi a = api.get();
                long wait = 1000;
                if (a != null) {
                    try {
                        CasterApi.Result r = a.get("/api/pc-remote/audio", 2500);
                        if (r.ok() && r.body().length > 1) {
                            play(r.body());
                            lastSound = System.currentTimeMillis();
                        }
                    } catch (java.io.IOException ignored) {
                        // phone not reachable right now
                    }
                    wait = System.currentTimeMillis() - lastSound < 3000 ? 80 : 1000;
                }
                if (line != null && System.currentTimeMillis() - lastSound > 5000) {
                    closeLine();
                }
                Thread.sleep(wait);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            closeLine();
        }
    }

    private void play(byte[] pcm) {
        try {
            if (line == null) {
                line = AudioSystem.getSourceDataLine(FORMAT);
                line.open(FORMAT, 16_000 * 2); // about one second of buffer
                line.start();
            }
            int even = pcm.length & ~1; // whole 16-bit samples only
            line.write(pcm, 0, even);
        } catch (Throwable t) { // no sound device, or the module is missing
            note.accept("Cannot play the phone's microphone here: " + t.getClass().getSimpleName());
            closeLine();
        }
    }

    private void closeLine() {
        SourceDataLine l = line;
        line = null;
        if (l != null) {
            try {
                l.drain();
            } catch (Throwable ignored) {
                // closing anyway
            }
            l.close();
        }
    }
}
