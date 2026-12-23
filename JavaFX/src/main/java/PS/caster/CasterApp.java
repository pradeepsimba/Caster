package PS.caster;

import com.github.sarxos.webcam.Webcam;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The window of the PC app: pair with the phone running Caster, see the connection state, and decide what the
 * phone may do here. Built in code (no FXML); the old PCOID screen is still available with {@code --legacy}.
 */
public final class CasterApp {

    private static CasterClient client;

    private CasterApp() {}

    /** Stops the connection (tells the phone this PC is going away). Safe to call twice. */
    public static synchronized void shutdown() {
        if (client != null) {
            client.stop();
            client = null;
        }
    }

    public static Scene createScene(Stage stage) {
        CasterSettings settings = CasterSettings.load();

        Label title = new Label("Caster PC Remote");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        Label status = new Label("Starting…");
        status.setWrapText(true);
        Label note = new Label("");
        note.setWrapText(true);
        note.setStyle("-fx-text-fill: #8a6d00;");
        Label commands = new Label("");

        ImageView qrView = new ImageView();
        qrView.setFitWidth(190);
        qrView.setFitHeight(190);
        Label qrHelp = new Label("Or scan this with Caster on the phone:\nPC remote → Scan QR code");
        qrHelp.setWrapText(true);

        TextField host = new TextField(settings.phoneHost == null ? "" : settings.phoneHost);
        host.setPromptText("Phone address, e.g. 192.168.1.20");
        HBox.setHgrow(host, Priority.ALWAYS);
        TextField port = new TextField(String.valueOf(settings.phonePort));
        port.setPrefColumnCount(5);
        Button find = new Button("Find phone");
        ListView<String> found = new ListView<>();
        found.setPrefHeight(70);
        found.setPlaceholder(new Label("Phones found on this network appear here"));
        List<CasterDiscovery.Found> foundList = new ArrayList<>();

        TextField code = new TextField();
        code.setPromptText("Pairing code shown on the phone (optional)");
        HBox.setHgrow(code, Priority.ALWAYS);
        Button pair = new Button("Pair");
        pair.setDefaultButton(true);
        Button forget = new Button("Forget phone");

        CheckBox allow = new CheckBox("Allow the phone to run commands on this PC");
        allow.setSelected(settings.allowCommands);
        Label allowWarn = new Label("Off by default. When on, anyone who controls the paired phone can run programs here.");
        allowWarn.setWrapText(true);
        allowWarn.setStyle("-fx-text-fill: #a33; -fx-font-size: 11px;");

        ComboBox<String> camera = new ComboBox<>();
        camera.setPromptText("Camera for the phone's camera view");
        Button sendClip = new Button("Send my clipboard to the phone");
        Button getClip = new Button("Get the phone's clipboard");
        Button sendFile = new Button("Send a file to the phone…");

        CasterClient.Listener listener = new CasterClient.Listener() {
            @Override
            public void onStatus(String text, boolean connected) {
                Platform.runLater(() -> {
                    status.setText(text);
                    status.setStyle("-fx-font-weight: bold; -fx-text-fill: " + (connected ? "#1b7f3b" : "#555") + ";");
                });
            }

            @Override
            public void onCommandCount(long total) {
                Platform.runLater(() -> commands.setText(total + " commands received"));
            }

            @Override
            public void onNote(String text) {
                Platform.runLater(() -> note.setText(text));
            }
        };
        CasterClient c = new CasterClient(settings, listener);
        synchronized (CasterApp.class) {
            client = c;
        }
        Runnable showQr = () -> {
            String text = c.qrText();
            Platform.runLater(() -> qrView.setImage(text == null ? null : qrImage(text, 190)));
        };
        c.onQrPaired(showQr); // a QR code is good for one pairing: show the next one
        String firstQr = c.startQrPairing();
        qrView.setImage(firstQr == null ? null : qrImage(firstQr, 190));
        if (!c.inputAvailable()) {
            note.setText("Mouse and keyboard control is not available on this desktop (no AWT Robot).");
        }

        find.setOnAction(e -> {
            find.setDisable(true);
            status.setText("Searching the network…");
            found.getItems().clear();
            foundList.clear();
            int p = parsePort(port.getText());
            c.scan(p, results -> Platform.runLater(() -> {
                find.setDisable(false);
                foundList.addAll(results);
                for (CasterDiscovery.Found f : results) {
                    found.getItems().add(f.name() + "  (" + f.host() + ")");
                }
                status.setText(results.isEmpty() ? "No phone found. Is Caster open on the phone, on the same Wi-Fi?"
                        : "Pick your phone, then press Pair");
                if (results.size() == 1) {
                    found.getSelectionModel().select(0);
                }
            }));
        });
        found.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
            int i = b.intValue();
            if (i >= 0 && i < foundList.size()) {
                host.setText(foundList.get(i).host());
                port.setText(String.valueOf(foundList.get(i).port()));
            }
        });
        pair.setOnAction(e -> {
            String h = host.getText().trim();
            if (h.isEmpty()) {
                status.setText("Enter the phone's address or press Find phone");
                return;
            }
            c.pair(h, parsePort(port.getText()), code.getText());
        });
        forget.setOnAction(e -> {
            c.forget();
            commands.setText("");
        });
        allow.selectedProperty().addListener((o, a, b) -> {
            settings.allowCommands = b;
            settings.save();
        });
        camera.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
            if (b.intValue() >= 0) {
                settings.cameraIndex = b.intValue();
                settings.save();
            }
        });
        sendClip.setOnAction(e -> {
            String text = Clipboard.getSystemClipboard().getString();
            if (text == null || text.isEmpty()) {
                note.setText("Your clipboard has no text");
                return;
            }
            new Thread(() -> {
                boolean ok = c.sendClipboard(text);
                Platform.runLater(() -> note.setText(ok ? "Clipboard sent to the phone" : "Could not send the clipboard"));
            }, "Caster clipboard").start();
        });
        getClip.setOnAction(e -> new Thread(() -> {
            String text = c.fetchClipboard();
            Platform.runLater(() -> {
                if (text == null || text.isEmpty()) {
                    note.setText("The phone's clipboard is empty");
                } else {
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString(text);
                    Clipboard.getSystemClipboard().setContent(cc);
                    note.setText("Copied the phone's clipboard");
                }
            });
        }, "Caster clipboard").start());
        sendFile.setOnAction(e -> {
            File f = new FileChooser().showOpenDialog(stage);
            if (f != null) {
                note.setText("Sending " + f.getName() + "…");
                new Thread(() -> {
                    boolean ok = c.sendFile(f);
                    Platform.runLater(() -> note.setText(ok ? "Sent " + f.getName() : "Could not send " + f.getName()));
                }, "Caster upload").start();
            }
        });

        // the camera list can take a while (drivers): fill it in the background
        Thread cams = new Thread(() -> {
            try {
                List<String> names = new ArrayList<>();
                for (Webcam w : Webcam.getWebcams(8000, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    names.add(w.getName());
                }
                Platform.runLater(() -> {
                    camera.getItems().setAll(names);
                    if (!names.isEmpty()) {
                        camera.getSelectionModel().select(Math.min(settings.cameraIndex, names.size() - 1));
                    }
                });
            } catch (Throwable t) {
                Platform.runLater(() -> camera.setPromptText("No camera found"));
            }
        }, "Caster camera list");
        cams.setDaemon(true);
        cams.start();

        VBox root = new VBox(10,
                title, status, commands,
                section("Phone"),
                new HBox(6, host, new Label(":"), port, find),
                found,
                new HBox(6, code, pair, forget),
                new HBox(14, qrView, qrHelp),
                section("What the phone may do"),
                allow, allowWarn,
                camera,
                section("Share"),
                new HBox(6, sendClip, getClip),
                sendFile,
                note);
        root.setPadding(new Insets(16));
        root.setAlignment(Pos.TOP_LEFT);
        root.setPrefWidth(520);

        stage.setTitle("Caster PC Remote");
        Scene scene = new Scene(root);
        // start talking to the remembered phone once the window exists
        Platform.runLater(c::start);
        return scene;
    }

    /** The QR code for {@code text} as a picture, or null if it cannot be made. */
    static WritableImage qrImage(String text, int size) {
        try {
            var matrix = new com.google.zxing.MultiFormatWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
                    java.util.Map.of(com.google.zxing.EncodeHintType.MARGIN, 1));
            WritableImage img = new WritableImage(matrix.getWidth(), matrix.getHeight());
            var pw = img.getPixelWriter();
            for (int x = 0; x < matrix.getWidth(); x++) {
                for (int y = 0; y < matrix.getHeight(); y++) {
                    pw.setArgb(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
            return img;
        } catch (Exception e) {
            return null;
        }
    }

    private static Label section(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold; -fx-padding: 8 0 0 0;");
        return l;
    }

    static int parsePort(String text) {
        try {
            int p = Integer.parseInt(text.trim());
            return p >= 1 && p <= 65535 ? p : 8080;
        } catch (NumberFormatException e) {
            return 8080;
        }
    }
}
