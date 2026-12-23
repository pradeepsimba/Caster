package PS.remotecontrolpc;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.net.ServerSocket;
import java.net.Socket;

public class Microphone {

    private int bufferSize;

    public Microphone(int bufferSize) {
        this.bufferSize = bufferSize;
    }

    public void run() {

        ServerSocket audioServerSocket = null;
        Socket audioSocket = null;
        BufferedInputStream bis = null;
        SourceDataLine sourceDataLine = null;

        AudioFormat audioFormat = new AudioFormat(44100f, 16, 1, true, false);

        try {
            audioServerSocket = new ServerSocket(MainScreenController.clientSocket.getLocalPort() + 50);
            audioServerSocket.setSoTimeout(7000);
            audioSocket = audioServerSocket.accept();
            audioSocket.setSoTimeout(7000);
            bis = new BufferedInputStream(audioSocket.getInputStream());
            byte[] buf = new byte[bufferSize];

            sourceDataLine = (SourceDataLine) AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, audioFormat));
            sourceDataLine.open(audioFormat);
            sourceDataLine.start();

            int n;
            // readNBytes keeps 16-bit frames aligned; plain read() may return a short/odd count
            // and the old code wrote the whole (partly stale) buffer every time
            while ((n = bis.readNBytes(buf, 0, bufferSize)) > 0) {
                sourceDataLine.write(buf, 0, n - (n % 2));
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
        finally {
            try {
                if (sourceDataLine != null) {
                    // getMicrosecondPosition() is the TOTAL played time, sleeping that long
                    // after the stream ends could block for hours; just drain what is buffered
                    sourceDataLine.drain();
                    sourceDataLine.close();
                }
                if (bis != null) {
                    bis.close();
                }
                if (audioSocket != null) {
                    audioSocket.close();
                }
                if (audioServerSocket != null) {
                    audioServerSocket.close();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}