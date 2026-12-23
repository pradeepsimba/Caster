package PS.remotecontrolpc;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class PhoneScreenViewer {
    private static final ThreadPoolExecutor INPUT = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(16),
            task -> {
                Thread thread = new Thread(task, "PCOID phone control");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private static PhoneScreenViewer current;
    private final Socket client;
    private final URI origin;
    private final Stage stage = new Stage();
    private final ImageView view = new ImageView();
    private final AtomicReference<PendingFrame> nextFrame = new AtomicReference<>();
    private final Label streamStatus = new Label();
    private final PasswordField pin = new PasswordField();
    private PhoneScreenStream stream;
    private final AnimationTimer displayFrames = new AnimationTimer() {
        @Override
        public void handle(long now) {
            PendingFrame pending = nextFrame.getAndSet(null);
            if (pending != null && pending.stream == stream) {
                boolean firstFrame = view.getImage() == null;
                view.setImage(pending.image);
                if (firstFrame) updateControls();
                streamStatus.setText("");
            }
        }
    };
    private final Label status = new Label();
    private final Label controlHint = new Label();
    private final Button back = new Button("Back");
    private final Button home = new Button("Home");
    private final Button stop = new Button("Stop control");
    private String token;
    private FramePoint press;

    static void open(Socket client, int port, String token) throws URISyntaxException {
        if (port < 1 || port > 65535 || !token.matches("(?:[a-f0-9-]{36})?")) {
            return;
        }
        URI origin = new URI("http", null, client.getInetAddress().getHostAddress(), port, "/", null, null);
        Platform.runLater(() -> {
            if (client != MainScreenController.clientSocket) {
                return;
            }
            if (current != null) {
                current.stage.close();
            }
            current = new PhoneScreenViewer(client, origin, token);
            current.stage.show();
        });
    }

    static void revoke(Socket client, String token) {
        Platform.runLater(() -> {
            if (current != null && current.client == client &&
                    (token == null || token.equals(current.token))) {
                current.token = "";
                current.press = null;
                current.updateControls();
            }
        });
    }

    private PhoneScreenViewer(Socket client, URI origin, String token) {
        this.client = client;
        this.origin = origin;
        this.token = token;

        back.setOnAction(event -> send("back"));
        home.setOnAction(event -> send("home"));
        stop.setOnAction(event -> endControl());
        var toolbar = new HBox(10, status, back, home, stop);
        toolbar.setPadding(new Insets(8));
        updateControls();

        pin.setPromptText("Stream PIN");
        pin.setPrefColumnCount(8);
        pin.setOnAction(event -> connectStream());
        var reload = new Button("Connect");
        reload.setOnAction(event -> connectStream());
        var connectionBar = new HBox(10, pin, reload, streamStatus);
        connectionBar.setPadding(new Insets(0, 8, 8, 8));

        var viewport = new StackPane(view);
        viewport.setStyle("-fx-background-color: black;");
        view.setPreserveRatio(true);
        view.fitWidthProperty().bind(viewport.widthProperty());
        view.fitHeightProperty().bind(viewport.heightProperty());
        viewport.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && !this.token.isEmpty()) {
                press = pointOnFrame(event.getSceneX(), event.getSceneY());
                if (press != null) event.consume();
            }
        });
        viewport.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            FramePoint start = press;
            press = null;
            if (start == null || event.getButton() != MouseButton.PRIMARY || this.token.isEmpty()) return;
            FramePoint end = pointOnFrame(event.getSceneX(), event.getSceneY());
            if (end == null || start.width != end.width || start.height != end.height) return;
            if (start.pixel.distance(end.pixel) < 5) end = start;
            send("gesture " + start.normalized.getX() + " " + start.normalized.getY()
                    + " " + end.normalized.getX() + " " + end.normalized.getY()
                    + " " + start.width + " " + start.height);
            event.consume();
        });

        var layout = new BorderPane(viewport);
        controlHint.setWrapText(true);
        controlHint.setStyle("-fx-text-fill: #555555;");
        controlHint.setPadding(new Insets(0, 8, 8, 8));
        layout.setTop(new VBox(toolbar, connectionBar, controlHint));
        stage.setScene(new Scene(layout, 540, 800));
        stage.setTitle("PCOID Phone Screen");
        stage.setOnHidden(event -> {
            endControl();
            displayFrames.stop();
            if (stream != null) stream.close();
            if (current == this) current = null;
        });
        displayFrames.start();
        connectStream();
    }

    private void updateControls() {
        boolean enabled = !token.isEmpty();
        status.setText(enabled ? "Phone control enabled" : "View only");
        controlHint.setText(enabled
                ? "Click to tap, drag to swipe. Back and Home work too. Stop control ends it."
                : "To control the phone: on the phone open Mobile screen cast, tap the send button and choose \"Enable PC control (guided)\".");
        back.setDisable(!enabled || view.getImage() == null);
        home.setDisable(!enabled || view.getImage() == null);
        stop.setDisable(!enabled);
    }

    private void endControl() {
        send("close");
        token = "";
        press = null;
        updateControls();
    }

    private void send(String action) {
        if (token.isEmpty()) return;
        String message = "phonectrl " + token + " " + action;
        INPUT.execute(() -> MainScreenController.sendPhoneControl(client, message));
    }

    private void connectStream() {
        String enteredPin = pin.getText().strip();
        if (!enteredPin.isEmpty() && !enteredPin.matches("[0-9]{4}")) {
            streamStatus.setText("Enter a four-digit PIN");
            return;
        }
        if (stream != null) stream.close();
        nextFrame.set(null);
        view.setImage(null);
        updateControls();
        press = null;
        streamStatus.setText("Connecting to the phone...");

        var connection = new PhoneScreenStream(origin, enteredPin);
        stream = connection;
        Thread reader = new Thread(() -> {
            try {
                connection.read(frame -> {
                    if (!connection.isClosed()) nextFrame.set(new PendingFrame(connection, frame));
                });
            } catch (IOException e) {
                Platform.runLater(() -> {
                    if (stream == connection && !connection.isClosed()) {
                        view.setImage(null);
                        updateControls();
                        nextFrame.set(null);
                        press = null;
                        streamStatus.setText(e.getMessage());
                    }
                });
            }
        }, "PCOID phone screen");
        reader.setDaemon(true);
        reader.start();
    }

    private FramePoint pointOnFrame(double x, double y) {
        Image frame = view.getImage();
        if (frame == null) return null;
        Point2D local = view.sceneToLocal(x, y);
        var bounds = view.getBoundsInLocal();
        double frameX = (local.getX() - bounds.getMinX()) / bounds.getWidth();
        double frameY = (local.getY() - bounds.getMinY()) / bounds.getHeight();
        if (!(frameX >= 0 && frameX <= 1 && frameY >= 0 && frameY <= 1)) return null;
        return new FramePoint(new Point2D(x, y), new Point2D(frameX, frameY),
                (int) frame.getWidth(), (int) frame.getHeight());
    }

    private record PendingFrame(PhoneScreenStream stream, Image image) {}

    private record FramePoint(Point2D pixel, Point2D normalized, int width, int height) {}
}
