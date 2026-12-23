package PS.caster;

import com.github.sarxos.webcam.Webcam;
import com.google.gson.JsonObject;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Dimension;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.MouseInfo;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Sends this PC's screen (or webcam) to the phone as JPEG pictures while the phone's live view is on.
 *
 * <p>The phone decides: {@code GET /api/pc-remote/screen} says whether it wants frames and with which settings
 * ({@code max_width, quality, fps, monitor, src}); every posted frame is answered with the same status. When it
 * does not want frames this only polls twice a second. (The phone's WebP setting is ignored: JPEG is always
 * sent and the phone decodes any image format.)
 */
final class FramePusher implements Runnable {

    /** The phone's current wish. */
    record Config(boolean active, int maxWidth, int quality, int fps, int monitor, String source) {
        static Config parse(CasterApi.Result r) {
            JsonObject o = r.json();
            boolean active = o.has("active") && o.get("active").getAsBoolean();
            JsonObject c = o.has("config") && o.get("config").isJsonObject() ? o.getAsJsonObject("config") : new JsonObject();
            return new Config(active,
                    clamp(num(c, "max_width", 854), 160, 3840),
                    clamp(num(c, "quality", 60), 20, 95),
                    clamp(num(c, "fps", 15), 1, 30),
                    Math.max(1, num(c, "monitor", 1)),
                    c.has("src") && "webcam".equalsIgnoreCase(c.get("src").getAsString()) ? "webcam" : "screen");
        }

        private static int num(JsonObject o, String k, int def) {
            try {
                return o.has(k) ? o.get(k).getAsInt() : def;
            } catch (RuntimeException e) {
                return def;
            }
        }

        private static int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }

    /** Makes one picture for the current wish; null if there is none right now. */
    interface Source {
        byte[] frame(Config cfg) throws Exception;
    }

    private final Supplier<CasterApi> api;
    private final CasterSettings settings;
    private final Consumer<String> note;
    private final Source screenSource;
    private volatile boolean running = true;
    private Robot robot;
    private Webcam camera;
    private int cameraIndex = -1;
    private volatile String lastNote = "";

    FramePusher(Supplier<CasterApi> api, CasterSettings settings, Consumer<String> note) {
        this(api, settings, note, null);
    }

    /** {@code screenSource} replaces the real screen capture (tests). */
    FramePusher(Supplier<CasterApi> api, CasterSettings settings, Consumer<String> note, Source screenSource) {
        this.api = api;
        this.settings = settings;
        this.note = note;
        this.screenSource = screenSource != null ? screenSource : this::screenFrame;
    }

    void stop() {
        running = false;
    }

    private void say(String text) {
        if (!text.equals(lastNote)) {
            lastNote = text;
            note.accept(text);
        }
    }

    @Override
    public void run() {
        Config cfg = null;
        try {
            while (running) {
                CasterApi a = api.get();
                if (a == null) {
                    Thread.sleep(500);
                    continue;
                }
                long started = System.nanoTime();
                try {
                    if (cfg == null || !cfg.active()) {
                        closeCamera();
                        cfg = Config.parse(a.get("/api/pc-remote/screen", 2500));
                        if (!cfg.active()) {
                            Thread.sleep(450);
                            continue;
                        }
                    }
                    byte[] jpeg = "webcam".equals(cfg.source()) ? webcamFrame(cfg) : screenSource.frame(cfg);
                    if (cfg.source().equals("screen")) {
                        closeCamera();
                    }
                    if (jpeg == null) {
                        Thread.sleep(500);
                        cfg = Config.parse(a.get("/api/pc-remote/screen", 2500));
                        continue;
                    }
                    CasterApi.Result r = a.post("/api/pc-remote/screen", "image/jpeg", jpeg, 4000);
                    if (r.status() == 401) {
                        Thread.sleep(1000);
                        continue;
                    }
                    cfg = Config.parse(r);
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    cfg = null;
                    Thread.sleep(800);
                    continue;
                }
                long frameMs = 1000L / Math.max(1, cfg.fps());
                long spent = (System.nanoTime() - started) / 1_000_000L;
                if (spent < frameMs) {
                    Thread.sleep(frameMs - spent);
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            closeCamera();
        }
    }

    // ---- screen ----

    private byte[] screenFrame(Config cfg) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            say("No screen to share (headless)");
            return null;
        }
        if (robot == null) {
            robot = new Robot();
        }
        GraphicsDevice[] devices = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
        if (devices.length == 0) {
            return null;
        }
        GraphicsDevice dev = devices[Math.min(devices.length, cfg.monitor()) - 1];
        Rectangle bounds = dev.getDefaultConfiguration().getBounds();
        BufferedImage shot = robot.createScreenCapture(bounds);
        drawPointer(shot, bounds);
        say("Sharing the screen");
        return encode(scale(shot, cfg.maxWidth()), cfg.quality());
    }

    /** Robot screenshots have no mouse pointer: draw a small arrow where it is so the phone user can see it. */
    private static void drawPointer(BufferedImage img, Rectangle bounds) {
        PointerInfo info = MouseInfo.getPointerInfo();
        if (info == null) {
            return;
        }
        int x = info.getLocation().x - bounds.x;
        int y = info.getLocation().y - bounds.y;
        if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight()) {
            return;
        }
        var g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // simple arrow: white body, black outline
            int[] px = {x, x, x + 5, x + 9, x + 12, x + 8, x + 14};
            int[] py = {y, y + 20, y + 15, y + 22, y + 20, y + 14, y + 14};
            g.setColor(java.awt.Color.WHITE);
            g.fillPolygon(px, py, px.length);
            g.setColor(java.awt.Color.BLACK);
            g.drawPolygon(px, py, px.length);
        } finally {
            g.dispose();
        }
    }

    // ---- webcam ----

    private byte[] webcamFrame(Config cfg) {
        try {
            if (camera == null || cameraIndex != settings.cameraIndex || !camera.isOpen()) {
                closeCamera();
                List<Webcam> cams = Webcam.getWebcams(5000, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (cams.isEmpty()) {
                    say("No camera found on this PC");
                    return null;
                }
                cameraIndex = Math.max(0, Math.min(cams.size() - 1, settings.cameraIndex));
                camera = cams.get(cameraIndex);
                pickSize(camera, cfg.maxWidth());
                camera.open();
            }
            BufferedImage img = camera.getImage();
            if (img == null) {
                return null;
            }
            say("Sharing the camera");
            return encode(scale(img, cfg.maxWidth()), cfg.quality());
        } catch (Throwable t) {
            say("The camera could not be opened: " + t.getClass().getSimpleName());
            closeCamera();
            return null;
        }
    }

    private static void pickSize(Webcam cam, int maxWidth) {
        Dimension best = null;
        for (Dimension d : cam.getViewSizes()) {
            if (d.width <= Math.max(maxWidth, 640) && (best == null || d.width > best.width)) {
                best = d;
            }
        }
        if (best != null) {
            cam.setViewSize(best);
        }
    }

    private void closeCamera() {
        Webcam c = camera;
        camera = null;
        cameraIndex = -1;
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
                // already gone
            }
        }
    }

    // ---- images ----

    static BufferedImage scale(BufferedImage src, int maxWidth) {
        if (src.getWidth() <= maxWidth) {
            return toRgb(src);
        }
        int w = maxWidth;
        int h = Math.max(1, Math.round(src.getHeight() * (w / (float) src.getWidth())));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB || src.getType() == BufferedImage.TYPE_3BYTE_BGR) {
            return src;
        }
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        var g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    static byte[] encode(BufferedImage img, int quality) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality / 100f);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 * 1024);
            try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(img, null, null), param);
            }
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }
}
