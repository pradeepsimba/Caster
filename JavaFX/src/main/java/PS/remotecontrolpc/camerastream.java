package PS.remotecontrolpc;

import com.github.sarxos.webcam.Webcam;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.TimeUnit;

public class camerastream implements Runnable {

    public class LastChanceHandler implements Thread.UncaughtExceptionHandler {

        @Override
        public void uncaughtException(Thread t, Throwable e) {
            // do not interrupt the thread that happened to initialise the server class (the FX
            // thread); a failing client stream only needs to be reported
            e.printStackTrace();
        }
    }

    private static final long FRAME_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1) / 30;
    private final Socket socket;
    private final ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
    private OutputStream outputStream;
    private final String boundary = "stream";

    public camerastream(Socket socket) {
        this.socket = socket;
        System.out.println("Server constructed using " + this.socket);
    }

    public void run() {

        // per-thread only: the old global default handler affected every thread in the JVM
        Thread.currentThread().setUncaughtExceptionHandler(new LastChanceHandler());

        try {
            outputStream = this.socket.getOutputStream();
            writeHeader(); // header needed at the start of the stream

            // loop fetching and serving images until requested to stop
            while (!Thread.currentThread().isInterrupted()) {
                long started = System.nanoTime();
                pushImage();
                long remaining = FRAME_INTERVAL_NANOS - (System.nanoTime() - started);
                if (remaining > 0) {
                    TimeUnit.NANOSECONDS.sleep(remaining);
                }
            }
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        catch (IOException | AWTException e) { // catch the normal thread termination if a client leaves
            return; // don't fail; clients may want to connect
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            System.out.println("Client thread terminated");
        }
    }

    private void writeHeader() throws IOException, SocketException {
        outputStream.write(("HTTP/1.0 200 OK\r\n" +
                "Connection: close\r\n" +
                "Max-Age: 0\r\n" +
                "Expires: 0\r\n" +
                "Cache-Control: no-store, no-cache, must-revalidate, pre-check=0, post-check=0, max-age=0\r\n" +
                "Pragma: no-cache\r\n" +
                "Content-Type: multipart/x-mixed-replace; " +
                "boundary=" + boundary + "\r\n" +
                "\r\n" +
                "--" + boundary + "\r\n").getBytes());
    }

    public void pushImage() throws IOException, AWTException {

        camid ci=new camid();
        Webcam a=Webcam.getWebcams().get(ci.getCams());
        a.open();


        BufferedImage frame = a.getImage();
        if (frame == null) {
            return;
        }
        jpeg.reset();
        ImageIO.write(frame, "jpg", jpeg);
        outputStream.write(("Content-type: image/jpeg\r\n" +
                "Content-Length: " + jpeg.size() + "\r\n" +
                "\r\n").getBytes());

        jpeg.writeTo(outputStream);

        outputStream.write(("\r\n--" + boundary + "\r\n").getBytes());
    }


}