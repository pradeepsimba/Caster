package PS;

import PS.annotation.WebkitCall;
import PS.config.TerminalConfig;
import PS.helper.ThreadHelper;
import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.pty4j.WinSize;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import org.apache.commons.lang3.SystemUtils;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;

public class Terminal extends TerminalView {

    private PtyProcess process;
    private final ObjectProperty<Writer> outputWriterProperty;
    private final Path terminalPath;
    private String[] termCommand;
    private final LinkedBlockingQueue<String> commandQueue;

    public Terminal() {
        this(null, null);
    }

    public Terminal(TerminalConfig terminalConfig, Path terminalPath) {
        setTerminalConfig(terminalConfig);
        this.terminalPath = terminalPath;
        outputWriterProperty = new SimpleObjectProperty<>();
        commandQueue = new LinkedBlockingQueue<>();
    }

    @WebkitCall
    public void command(String command) {
        try {
            commandQueue.put(command);
        } catch (final InterruptedException e) {
            throw new RuntimeException(e);
        }
        ThreadHelper.start(() -> {
            // poll + write must be atomic, otherwise concurrent workers reorder the keystrokes
            synchronized (commandQueue) {
                try {
                    final String commandToExecute = commandQueue.poll();
                    final Writer writer = getOutputWriter();
                    if (commandToExecute == null || writer == null) {
                        return;
                    }
                    writer.write(commandToExecute);
                    writer.flush();
                } catch (final IOException e) {
                    e.printStackTrace();
                }
            }
        });
    }

    @Override
    public void onTerminalReady() {
        ThreadHelper.start(() -> {
            try {
                initializeProcess();
            } catch (final Exception e) {
                e.printStackTrace();
            }
        });
    }

    private void initializeProcess() throws Exception {
        final Path dataDir = getDataDir();
        if (SystemUtils.IS_OS_WINDOWS) {
            this.termCommand = getTerminalConfig().getWindowsTerminalStarter().split("\\s+");
        } else {
            this.termCommand = getTerminalConfig().getUnixTerminalStarter().split("\\s+");
        }

        final Map<String, String> envs = new HashMap<>(System.getenv());
        envs.put("TERM", "xterm");

        // only point pty4j at our own folder if it really exists, otherwise let it use its bundled natives
        if (Files.isDirectory(dataDir.resolve("libpty"))) {
            System.setProperty("PTY_LIB_FOLDER", dataDir.resolve("libpty").toString());
        }

        if (Objects.nonNull(terminalPath) && Files.exists(terminalPath)) {
            this.process = new PtyProcessBuilder(termCommand)
                    .setEnvironment(envs)
                    .setDirectory(terminalPath.toString())
                    .start();
        } else {
            this.process = new PtyProcessBuilder(termCommand)
                    .setEnvironment(envs)
                    .start();
        }

        columnsProperty().addListener(evt -> updateWinSize());
        rowsProperty().addListener(evt -> updateWinSize());
        updateWinSize();
        setInputReader(new BufferedReader(new InputStreamReader(process.getInputStream())));
        setErrorReader(new BufferedReader(new InputStreamReader(process.getErrorStream())));
        setOutputWriter(new BufferedWriter(new OutputStreamWriter(process.getOutputStream())));
        focusCursor();

        countDownLatch.countDown();

        process.waitFor();
    }

    private Path getDataDir() {
        final String userHome = System.getProperty("user.home");
        final Path dataDir = Paths.get(userHome).resolve(".terminalfx");
        return dataDir;
    }

    public Path getTerminalPath() {
        return terminalPath;
    }

    private void updateWinSize() {
        try {
            process.setWinSize(new WinSize(getColumns(), getRows()));
        } catch (Exception e) {

        }
    }

    public ObjectProperty<Writer> outputWriterProperty() {
        return outputWriterProperty;
    }

    public Writer getOutputWriter() {
        return outputWriterProperty.get();
    }

    public void setOutputWriter(Writer writer) {
        outputWriterProperty.set(writer);
    }

    public PtyProcess getProcess() {
        return process;
    }

}
