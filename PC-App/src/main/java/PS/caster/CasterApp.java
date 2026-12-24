package PS.caster;

import com.github.sarxos.webcam.Webcam;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The window of the PC app. It follows the phone app's look: dark "Midnight Studio" surfaces with an Electric Iris
 * accent, rounded cards, a gradient hero and a live status pill (all in {@code caster.css}).
 * Pages: Phone (pairing), Controls (what the phone may do), Share (clipboard and files) and About.
 */
public final class CasterApp {

    private static CasterClient client;

    private CasterApp() {}

    /** Lets tests and the screenshot tool drive the window without a phone. */
    static final class Handle {
        Consumer<Integer> showPage;
        java.util.function.BiConsumer<String, Boolean> setStatus;
        Runnable showDemoPhones;
    }

    static Handle lastHandle;

    /** Stops the connection (tells the phone this PC is going away). Safe to call twice. */
    public static synchronized void shutdown() {
        if (client != null) {
            client.stop();
            client = null;
        }
    }

    public static Scene createScene(Stage stage) {
        CasterSettings settings = CasterSettings.load();
        Ui ui = new Ui(stage, settings);
        stage.setTitle("Caster PC Remote");
        stage.getIcons().setAll(new javafx.scene.image.Image(CasterApp.class.getResource("/Caster.png").toExternalForm()));
        stage.setMinWidth(900);
        stage.setMinHeight(620);
        Scene scene = new Scene(ui.root, 1040, 700);
        scene.getStylesheets().add(CasterApp.class.getResource("/PS/caster/caster.css").toExternalForm());
        lastHandle = ui.handle;
        // start talking to the remembered phone once the window exists
        Platform.runLater(ui.client::start);
        return scene;
    }

    static int parsePort(String text) {
        try {
            int p = Integer.parseInt(text.trim());
            return p >= 1 && p <= 65535 ? p : 8080;
        } catch (NumberFormatException e) {
            return 8080;
        }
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

    // =================================================================================================

    private static final class Ui {
        final Stage stage;
        final CasterSettings settings;
        final CasterClient client;
        final Handle handle = new Handle();

        String statusText = "Starting…";
        final BooleanProperty connected = new SimpleBooleanProperty();
        /** The theme: the top-bar button and the About switch both change this one value. */
        final BooleanProperty dark = new SimpleBooleanProperty(true);
        final Button themeButton = new Button();
        final LongProperty commands = new SimpleLongProperty();
        final ObservableList<String> activity = FXCollections.observableArrayList();
        final UiKit.Snackbar snackbar = new UiKit.Snackbar();

        final StackPane root = new StackPane();
        final StackPane pages = new StackPane();
        final Label pageTitle = UiKit.label("", "title-l");
        final String[] pageNames = {"Phone", "Controls", "Gamepad", "Share", "About"};
        final ToggleGroup navGroup = new ToggleGroup();

        final VBox devices = new VBox(8);
        final Button scanButton = UiKit.button("Scan network", "btn-tonal", "search");
        final TextField hostField = new TextField();
        final TextField portField = new TextField();
        final TextField codeField = new TextField();
        final List<CasterDiscovery.Found> found = new ArrayList<>();
        final ImageView qrView = new ImageView();
        final HBox hero = new HBox(18);
        final HBox statusPill = new HBox(8);
        final Label pillText = UiKit.label("");
        final Region pillDot = new Region();
        final ComboBox<String> camera = new ComboBox<>();
        final FlowPane chips = new FlowPane(8, 8);
        final Label commandsChip = UiKit.label("0 commands received");
        final Label firewallText = UiKit.wrapped("");
        final Button firewallButton = UiKit.button("Allow Caster", "btn-primary", "check");
        final HBox firewallBox = new HBox(12);
        final VBox received = new VBox(8);

        Ui(Stage stage, CasterSettings settings) {
            this.stage = stage;
            this.settings = settings;
            this.client = new CasterClient(settings, new CasterClient.Listener() {
                @Override
                public void onStatus(String text, boolean isConnected) {
                    Platform.runLater(() -> setStatus(text, isConnected));
                }

                @Override
                public void onCommandCount(long total) {
                    Platform.runLater(() -> commands.set(total));
                }

                @Override
                public void onNote(String text) {
                    Platform.runLater(() -> toast(text));
                }

                @Override
                public void onFileReceived(java.nio.file.Path file) {
                    Platform.runLater(() -> addReceived(file));
                }
            });
            synchronized (CasterApp.class) {
                CasterApp.client = client;
            }
            commands.addListener((o, a, b) -> commandsChip.setText(b + " commands received"));
            dark.set(settings.darkTheme);
            dark.addListener((o, a, b) -> {
                settings.darkTheme = b;
                settings.save();
                applyTheme();
            });
            applyTheme();
            build();
            wireClient();
        }

        // ---- state ----

        void setStatus(String text, boolean isConnected) {
            if (text.equals(statusText) && isConnected == connected.get()) {
                return; // nothing changed: do not rebuild the banner under the user's mouse
            }
            statusText = text;
            boolean cameUp = isConnected && !connected.get();
            connected.set(isConnected);
            String lower = text.toLowerCase();
            String kind;
            if (isConnected) {
                kind = "ok";
            } else if (lower.startsWith("reconnecting") || lower.startsWith("waiting") || lower.startsWith("looking")
                    || lower.startsWith("starting") || lower.startsWith("searching") || lower.startsWith("connecting")) {
                kind = "warn";
            } else if (lower.contains("no caster") || lower.contains("no phone") || lower.contains("failed") || lower.contains("forgot")
                    || lower.contains("said no") || lower.contains("timed out") || lower.contains("https")) {
                kind = "bad";
            } else {
                kind = "idle";
            }
            statusPill.getStyleClass().removeAll("ok", "warn", "bad");
            if (!kind.equals("idle")) {
                statusPill.getStyleClass().add(kind);
            }
            pillText.setText(isConnected ? "Connected" : text.startsWith("Disconnected") ? "Disconnected" : text.length() > 40 ? text.substring(0, 38) + "…" : text);
            if (cameUp) {
                log("Connected to " + phoneName());
            }
            renderHero();
        }

        String phoneName() {
            return settings.phoneName == null || settings.phoneName.isBlank() ? "your phone" : settings.phoneName;
        }

        void log(String what) {
            activity.add(0, LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) + "   " + what);
            while (activity.size() > 60) {
                activity.remove(activity.size() - 1);
            }
        }

        void toast(String text) {
            snackbar.show(text);
            log(text);
        }

        void applyTheme() {
            root.getStyleClass().removeAll("dark", "light");
            root.getStyleClass().add(settings.darkTheme ? "dark" : "light");
            themeButton.setGraphic(UiKit.icon(settings.darkTheme ? "sun" : "moon", 18));
        }

        // ---- shell ----

        void build() {
            BorderPane shell = new BorderPane();
            shell.setLeft(sidebar());
            BorderPane main = new BorderPane();
            main.setTop(topbar());
            Node[] contents = {phonePage(), controlsPage(), GamepadPage.build(settings, client, this::toast), sharePage(), aboutPage()};
            for (Node n : contents) {
                ScrollPane sp = new ScrollPane(n);
                sp.setFitToWidth(true);
                sp.getStyleClass().add("page-scroll");
                sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                sp.setVisible(false);
                sp.setManaged(false);
                pages.getChildren().add(sp);
            }
            main.setCenter(pages);
            shell.setCenter(main);
            root.getChildren().addAll(shell, snackbar);
            showPage(0);
            handle.showPage = this::showPage;
            handle.setStatus = this::setStatus;
            handle.showDemoPhones = () -> {
                found.clear();
                found.add(new CasterDiscovery.Found("192.168.1.24", 8080, "Pixel 9 Pro"));
                found.add(new CasterDiscovery.Found("192.168.1.31", 8080, "Galaxy Tab S9"));
                renderDevices();
            };
        }

        void showPage(int index) {
            pageTitle.setText(pageNames[index]);
            for (int i = 0; i < pages.getChildren().size(); i++) {
                Node p = pages.getChildren().get(i);
                boolean on = i == index;
                p.setManaged(on);
                p.setVisible(on);
                if (on) {
                    p.setOpacity(0);
                    FadeTransition f = new FadeTransition(Duration.millis(160), p);
                    f.setToValue(1);
                    f.play();
                }
            }
            if (index < navGroup.getToggles().size()) {
                navGroup.selectToggle(navGroup.getToggles().get(index));
            }
        }

        Node sidebar() {
            VBox side = new VBox(6);
            side.getStyleClass().add("sidebar");
            side.setPadding(new Insets(20, 14, 18, 14));
            side.setPrefWidth(212);
            side.setMinWidth(212);

            ImageView logo = new ImageView(UiKit.logo(96));
            logo.setFitWidth(42);
            logo.setFitHeight(42);
            HBox brand = new HBox(12, logo, new VBox(0, UiKit.label("Caster", "title-l"), UiKit.label("PC Remote", "caption")));
            brand.setAlignment(Pos.CENTER_LEFT);
            brand.setPadding(new Insets(0, 6, 18, 6));
            side.getChildren().add(brand);

            String[][] items = {{"Phone", "phone"}, {"Controls", "tune"}, {"Gamepad", "gamepad"}, {"Share", "share"}, {"About", "info"}};
            for (int i = 0; i < items.length; i++) {
                ToggleButton b = new ToggleButton(items[i][0]);
                b.setGraphic(UiKit.icon(items[i][1], 20));
                b.getStyleClass().add("nav-item");
                b.setToggleGroup(navGroup);
                b.setMaxWidth(Double.MAX_VALUE);
                int idx = i;
                b.setOnAction(e -> showPage(idx));
                side.getChildren().add(b);
            }
            side.getChildren().add(UiKit.spacer());
            side.getChildren().add(UiKit.wrapped("Your phone and this PC must be on the same Wi-Fi.", "caption"));
            return side;
        }

        Node topbar() {
            HBox bar = new HBox(12);
            bar.getStyleClass().add("topbar");
            bar.setPadding(new Insets(14, 24, 14, 28));
            bar.setAlignment(Pos.CENTER_LEFT);

            pillDot.getStyleClass().add("dot");
            pillDot.setMinSize(9, 9);
            pillDot.setPrefSize(9, 9);
            pillDot.setMaxSize(9, 9);
            statusPill.getStyleClass().add("pill");
            statusPill.setAlignment(Pos.CENTER_LEFT);
            statusPill.getChildren().addAll(pillDot, pillText);
            pillText.setText("Starting…");
            statusPill.setMaxHeight(Region.USE_PREF_SIZE);

            themeButton.getStyleClass().add("btn-outline");
            themeButton.setGraphic(UiKit.icon(settings.darkTheme ? "sun" : "moon", 18));
            themeButton.setTooltip(new Tooltip("Switch between dark and light"));
            themeButton.setOnAction(e -> dark.set(!dark.get()));
            bar.getChildren().addAll(pageTitle, UiKit.spacer(), statusPill, themeButton);
            return bar;
        }

        // ---- phone page ----

        Node phonePage() {
            VBox page = new VBox(18);
            page.getStyleClass().add("page");
            page.setPadding(new Insets(24, 28, 28, 28));

            hero.setPadding(new Insets(24));
            hero.setAlignment(Pos.CENTER_LEFT);

            hostField.setPromptText("Phone address, e.g. 192.168.1.20");
            hostField.setText(settings.phoneHost == null ? "" : settings.phoneHost);
            HBox.setHgrow(hostField, Priority.ALWAYS);
            portField.setText(String.valueOf(settings.phonePort));
            portField.setPrefColumnCount(5);
            Button manualPair = UiKit.button("Pair", "btn-primary", null);
            HBox manual = new HBox(8, hostField, portField, manualPair);
            manual.setAlignment(Pos.CENTER_LEFT);
            manual.setManaged(false);
            manual.setVisible(false);
            Button manualToggle = UiKit.button("Enter an address instead", "btn-link", null);
            manualToggle.setOnAction(e -> {
                boolean show = !manual.isVisible();
                manual.setVisible(show);
                manual.setManaged(show);
                manualToggle.setText(show ? "Hide the address field" : "Enter an address instead");
            });

            codeField.setPromptText("Pairing code from the phone (optional)");
            devices.getChildren().add(UiKit.wrapped("Press \u201CScan network\u201D to find phones running Caster on this Wi-Fi.", "caption"));
            HBox scanRow = new HBox(scanButton);
            scanRow.setAlignment(Pos.CENTER_LEFT);

            VBox pairing = UiKit.card("Nearby phones", "Open Caster on the phone, then choose it here.", "phone",
                    scanRow, devices,
                    UiKit.label("Pairing code", "title-m"), codeField,
                    UiKit.wrapped("With the code the phone accepts right away. Without it, tap \u201CAccept\u201D on the phone.", "caption"),
                    manualToggle, manual);
            HBox.setHgrow(pairing, Priority.ALWAYS);
            pairing.setMaxWidth(Double.MAX_VALUE);

            qrView.setFitWidth(200);
            qrView.setFitHeight(200);
            StackPane qrTile = new StackPane(qrView);
            qrTile.setStyle("-fx-background-color: white; -fx-background-radius: 16; -fx-padding: 12;");
            qrTile.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            VBox qrCard = UiKit.card("Scan to pair", "In Caster: Remote \u2192 PC \u2192 Scan QR code", "qr", qrTile);
            qrCard.setPrefWidth(290);
            qrCard.setMinWidth(290);
            qrCard.setMaxWidth(290);
            qrCard.setAlignment(Pos.TOP_CENTER);

            HBox row = new HBox(18, pairing, qrCard);
            row.setAlignment(Pos.TOP_LEFT);
            firewallBox.getStyleClass().add("warn-box");
            firewallBox.setAlignment(Pos.CENTER_LEFT);
            firewallText.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(firewallText, Priority.ALWAYS);
            firewallBox.getChildren().addAll(UiKit.icon("warning", 20), firewallText, firewallButton);
            firewallBox.setVisible(false);
            firewallBox.setManaged(false);
            firewallButton.setOnAction(e -> repairFirewall());
            page.getChildren().addAll(hero, firewallBox, row);

            scanButton.setOnAction(e -> scan());
            manualPair.setOnAction(e -> pairManual());
            hostField.setOnAction(e -> pairManual());
            codeField.setOnAction(e -> pairManual());
            renderHero();
            return page;
        }

        // ---- Windows Firewall ----

        /** Looks (in the background) whether Windows Firewall lets the phone's input reach this app. */
        void checkFirewall() {
            if (!WindowsFirewall.supported()) {
                return;
            }
            Thread t = new Thread(() -> {
                WindowsFirewall.Status st = WindowsFirewall.check();
                Platform.runLater(() -> showFirewall(st));
            }, "Caster firewall check");
            t.setDaemon(true);
            t.start();
        }

        void showFirewall(WindowsFirewall.Status st) {
            boolean problem = st == WindowsFirewall.Status.MISSING || st == WindowsFirewall.Status.BLOCKED;
            firewallText.setText(st == WindowsFirewall.Status.BLOCKED
                    ? "Windows Firewall is blocking Caster. Your phone can connect, but its mouse input will not arrive. "
                    + "One click fixes it (Windows asks for administrator permission)."
                    : "Windows Firewall may block your phone's mouse input on this network. "
                    + "One click lets Caster through (Windows asks for administrator permission).");
            firewallBox.setVisible(problem);
            firewallBox.setManaged(problem);
        }

        void repairFirewall() {
            firewallButton.setDisable(true);
            Thread t = new Thread(() -> {
                boolean ok = WindowsFirewall.repair();
                Platform.runLater(() -> {
                    firewallButton.setDisable(false);
                    if (ok) {
                        toast("Windows Firewall now lets Caster through");
                        showFirewall(WindowsFirewall.Status.OK);
                    } else {
                        toast("Windows Firewall was not changed (the administrator prompt was cancelled or refused)");
                    }
                });
            }, "Caster firewall repair");
            t.setDaemon(true);
            t.start();
        }

        void scan() {
            scanButton.setDisable(true);
            scanButton.setText("Scanning…");
            if (!connected.get()) {
                setStatus("Searching the network…", false);
            }
            client.scan(parsePort(portField.getText()), results -> Platform.runLater(() -> {
                scanButton.setDisable(false);
                scanButton.setText("Scan network");
                found.clear();
                found.addAll(results);
                renderDevices();
                if (!connected.get()) {
                    setStatus(results.isEmpty() ? "No phone found" : "Choose your phone", false);
                }
                if (results.isEmpty()) {
                    snackbar.show("No phone found. Is Caster open on the phone, on the same Wi-Fi?");
                }
            }));
        }

        void renderDevices() {
            devices.getChildren().clear();
            if (found.isEmpty()) {
                devices.getChildren().add(UiKit.wrapped("No phones yet. Press \u201CScan network\u201D.", "caption"));
                return;
            }
            for (CasterDiscovery.Found f : found) {
                Region dot = new Region();
                dot.getStyleClass().add("device-dot");
                dot.setMinSize(10, 10);
                dot.setMaxSize(10, 10);
                VBox text = new VBox(1, UiKit.label(f.name(), "title-m"), UiKit.label(f.host(), "caption"));
                Button pair = UiKit.button("Pair", "btn-primary", null);
                pair.setOnAction(e -> {
                    hostField.setText(f.host());
                    portField.setText(String.valueOf(f.port()));
                    client.pair(f.host(), f.port(), codeField.getText());
                });
                HBox r = new HBox(12, dot, text, UiKit.spacer(), pair);
                r.getStyleClass().add("device-row");
                r.setAlignment(Pos.CENTER_LEFT);
                devices.getChildren().add(r);
            }
        }

        void pairManual() {
            String h = hostField.getText().trim();
            if (h.isEmpty()) {
                snackbar.show("Enter the phone's address, or press Scan network.");
                return;
            }
            client.pair(h, parsePort(portField.getText()), codeField.getText());
        }

        void renderHero() {
            hero.getChildren().clear();
            hero.getStyleClass().removeAll("hero", "hero-connected");
            hero.getStyleClass().add(connected.get() ? "hero-connected" : "hero");
            boolean isPaired = settings.isPaired();

            StackPane badge = new StackPane(UiKit.icon(connected.get() ? "check" : "phone", 30, "icon-white"));
            badge.setStyle("-fx-background-color: rgba(255,255,255,0.18); -fx-background-radius: 18;");
            badge.setMinSize(60, 60);
            badge.setMaxSize(60, 60);

            VBox text = new VBox(5);
            Label title;
            Label sub;
            if (isPaired) {
                title = UiKit.label((connected.get() ? "Connected to " : "Paired with ") + phoneName(), "title-xl", "on-hero");
                sub = UiKit.wrapped(statusText, "on-hero-soft");
            } else {
                title = UiKit.label("Pair your phone", "title-xl", "on-hero");
                sub = UiKit.wrapped("Use your phone as a touchpad, keyboard, remote screen and more. Pick it below, or scan the QR code with Caster.", "on-hero-soft");
            }
            sub.setMaxWidth(520);
            text.getChildren().addAll(title, sub);
            if (isPaired) {
                HBox stat = new HBox(commandsChip);
                stat.getStyleClass().add("stat-chip");
                stat.setMaxWidth(Region.USE_PREF_SIZE);
                VBox.setMargin(stat, new Insets(8, 0, 0, 0));
                text.getChildren().add(stat);
            }
            hero.getChildren().addAll(badge, text, UiKit.spacer());
            if (isPaired) {
                boolean off = client.isDisconnected();
                Button link = UiKit.button(off ? "Connect" : "Disconnect", "btn-hero", null);
                link.setOnAction(e -> {
                    if (off) {
                        client.connect();
                    } else {
                        client.disconnect();
                        log("Disconnected from " + phoneName());
                    }
                });
                Button forget = UiKit.button("Forget phone", "btn-hero", null);
                forget.setOnAction(e -> confirmForget());
                HBox actions = new HBox(10, link, forget);
                actions.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                actions.setMinWidth(Region.USE_PREF_SIZE);
                hero.getChildren().add(actions);
            }
        }

        void confirmForget() {
            String name = phoneName();
            Alert a = new Alert(Alert.AlertType.CONFIRMATION, "This PC will stop answering " + name + " until you pair again.",
                    ButtonType.CANCEL, ButtonType.OK);
            a.setHeaderText("Forget " + name + "?");
            a.initOwner(stage);
            a.getDialogPane().getStylesheets().setAll(stage.getScene().getStylesheets());
            a.getDialogPane().getStyleClass().add(settings.darkTheme ? "dark" : "light");
            a.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
                client.forget();
                commands.set(0);
                log("Forgot " + name);
                setStatus("Not paired yet", false);
            });
        }

        // ---- controls page ----

        Node controlsPage() {
            VBox page = new VBox(18);
            page.setPadding(new Insets(24, 28, 28, 28));

            UiKit.Switch allow = new UiKit.Switch(settings.allowCommands);
            HBox warn = new HBox(10, UiKit.icon("warning", 20),
                    UiKit.wrapped("Anyone who controls the paired phone can run programs on this PC while this is on. Turn it on only when you need it."));
            warn.setAlignment(Pos.CENTER_LEFT);
            warn.getStyleClass().add("warn-box");
            warn.setManaged(settings.allowCommands);
            warn.setVisible(settings.allowCommands);
            VBox allowText = new VBox(2, UiKit.label("Run commands", "title-m"),
                    UiKit.wrapped("Let the phone run a command line on this PC and show what it prints. Off by default.", "caption"));
            allowText.setMaxWidth(430);
            HBox allowRow = new HBox(14, allowText, UiKit.spacer(), allow);
            allowRow.setAlignment(Pos.CENTER_LEFT);
            allow.selectedProperty().addListener((o, a, b) -> {
                settings.allowCommands = b;
                settings.save();
                warn.setManaged(b);
                warn.setVisible(b);
                renderChips();
                toast(b ? "The phone may now run commands on this PC" : "Commands from the phone are blocked again");
            });
            VBox permissions = UiKit.card("Phone permissions", "Everything else works as soon as the phone is paired.", "tune", allowRow, warn);

            camera.setPromptText("Looking for cameras…");
            camera.setMaxWidth(Double.MAX_VALUE);
            camera.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
                if (b.intValue() >= 0) {
                    settings.cameraIndex = b.intValue();
                    settings.save();
                }
            });
            VBox cameraCard = UiKit.card("PC camera", "The camera the phone sees when you turn on \u201CPC camera view\u201D.", "camera", camera);
            loadCameras();

            renderChips();
            VBox can = UiKit.card("What your phone can do here", null, "mouse", chips);
            page.getChildren().addAll(permissions, cameraCard, can);
            return page;
        }

        void renderChips() {
            chips.getChildren().clear();
            String[][] items = {{"Touchpad", "mouse"}, {"Keyboard & text", "keyboard"}, {"Media & volume", "power"}, {"Power & lock", "power"},
                    {"Live screen", "screen"}, {"PC camera", "camera"}, {"Task manager", "tasks"}, {"App launcher", "apps"},
                    {"Brightness & blank screen", "sun"}, {"Open links", "link"}, {"Tilt mouse", "phone"}, {"Clipboard", "clipboard"}, {"Send files", "upload"}};
            for (String[] i : items) {
                chips.getChildren().add(UiKit.chip(i[0], i[1], true));
            }
            chips.getChildren().add(UiKit.chip("Run commands", "tasks", settings.allowCommands));
        }

        void loadCameras() {
            Thread t = new Thread(() -> {
                try {
                    List<String> names = new ArrayList<>();
                    for (Webcam w : Webcam.getWebcams(8000, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                        names.add(w.getName());
                    }
                    Platform.runLater(() -> {
                        camera.getItems().setAll(names);
                        if (names.isEmpty()) {
                            camera.setPromptText("No camera found on this PC");
                        } else {
                            camera.getSelectionModel().select(Math.min(settings.cameraIndex, names.size() - 1));
                        }
                    });
                } catch (Throwable ex) {
                    Platform.runLater(() -> camera.setPromptText("No camera found on this PC"));
                }
            }, "Caster camera list");
            t.setDaemon(true);
            t.start();
        }

        // ---- share page ----

        /** Newest first; the list is for this run only, the files stay in the folder. */
        void addReceived(java.nio.file.Path file) {
            if (received.getUserData() == null) {
                received.getChildren().clear(); // the "nothing yet" line
                received.setUserData(Boolean.TRUE);
            }
            Label name = UiKit.label(file.getFileName().toString());
            name.setMinWidth(0);
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button openFile = UiKit.button("Open", "btn-tonal", "link");
            openFile.setMinWidth(Region.USE_PREF_SIZE);
            openFile.setOnAction(e -> openPath(file));
            HBox row = new HBox(10, name, gap, openFile);
            row.setAlignment(Pos.CENTER_LEFT);
            received.getChildren().add(0, row);
            while (received.getChildren().size() > 20) {
                received.getChildren().remove(received.getChildren().size() - 1);
            }
            toast("Received " + file.getFileName() + " from the phone");
        }

        /** Opens a file or folder with the desktop's own program (java.awt.Desktop hangs next to JavaFX on Linux). */
        void openPath(java.nio.file.Path path) {
            String os = System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT);
            String opener = os.startsWith("windows") ? "explorer" : os.startsWith("mac") ? "open" : "xdg-open";
            try {
                java.nio.file.Files.createDirectories(PhoneFiles.folder());
                new ProcessBuilder(opener, path.toString())
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
            } catch (java.io.IOException e) {
                toast("Could not open " + path.getFileName());
            }
        }

        Node sharePage() {
            VBox page = new VBox(18);
            page.setPadding(new Insets(24, 28, 28, 28));

            Button send = UiKit.button("Send my clipboard", "btn-primary", "upload");
            Button get = UiKit.button("Get the phone's clipboard", "btn-tonal", "clipboard");
            send.setOnAction(e -> {
                String text = Clipboard.getSystemClipboard().getString();
                if (text == null || text.isEmpty()) {
                    snackbar.show("Your clipboard has no text");
                    return;
                }
                runAsync(() -> client.sendClipboard(text), ok -> toast(ok ? "Clipboard sent to the phone" : "Could not send the clipboard"));
            });
            get.setOnAction(e -> {
                Thread t = new Thread(() -> {
                    String text = client.fetchClipboard();
                    Platform.runLater(() -> {
                        if (text == null || text.isEmpty()) {
                            snackbar.show("The phone's clipboard is empty");
                        } else {
                            ClipboardContent cc = new ClipboardContent();
                            cc.putString(text);
                            Clipboard.getSystemClipboard().setContent(cc);
                            toast("Copied the phone's clipboard");
                        }
                    });
                }, "Caster clipboard");
                t.setDaemon(true);
                t.start();
            });
            VBox clipboard = UiKit.card("Clipboard", "Copy on one device, paste on the other.", "clipboard", new HBox(10, send, get));

            Button choose = UiKit.button("Choose files…", "btn-primary", "upload");
            VBox drop = new VBox(10, UiKit.icon("upload", 34, "icon-primary"),
                    UiKit.label("Drop files here to send them to the phone", "title-m"), UiKit.label("or", "caption"), choose);
            drop.setAlignment(Pos.CENTER);
            drop.getStyleClass().add("drop-zone");
            drop.setPadding(new Insets(30));
            drop.setOnDragOver(e -> {
                if (e.getDragboard().hasFiles()) {
                    e.acceptTransferModes(TransferMode.COPY);
                    if (!drop.getStyleClass().contains("active")) {
                        drop.getStyleClass().add("active");
                    }
                }
                e.consume();
            });
            drop.setOnDragExited(e -> drop.getStyleClass().remove("active"));
            drop.setOnDragDropped(e -> {
                drop.getStyleClass().remove("active");
                List<File> files = e.getDragboard().hasFiles() ? e.getDragboard().getFiles() : List.of();
                files.forEach(this::sendFile);
                e.setDropCompleted(!files.isEmpty());
                e.consume();
            });
            choose.setOnAction(e -> {
                List<File> files = new FileChooser().showOpenMultipleDialog(stage);
                if (files != null) {
                    files.forEach(this::sendFile);
                }
            });

            ListView<String> list = new ListView<>(activity);
            list.setPrefHeight(230);
            list.setPlaceholder(UiKit.label("Nothing yet", "caption"));
            VBox activityCard = UiKit.card("Recent activity", null, "info", list);

            Button openFolder = UiKit.button("Open folder", "btn-tonal", "link");
            openFolder.setOnAction(e -> openPath(PhoneFiles.folder()));
            received.getChildren().add(UiKit.wrapped("Nothing yet. In Caster on the phone, open the PC remote, swipe to System "
                    + "and tap the send-file button. Files are saved in " + PhoneFiles.folder() + "."));
            VBox fromPhone = UiKit.card("From your phone", "Files the phone sends arrive here.", "phone", received, openFolder);

            // sending, receiving, then the clipboard
            page.getChildren().addAll(drop, fromPhone, clipboard, activityCard);
            return page;
        }

        void sendFile(File f) {
            if (!f.isFile()) {
                snackbar.show(f.getName() + " is a folder: only files can be sent");
                return;
            }
            snackbar.show("Sending " + f.getName() + "…");
            runAsync(() -> client.sendFile(f), ok -> toast(ok ? "Sent " + f.getName() : "Could not send " + f.getName()));
        }

        void runAsync(BooleanSupplier work, Consumer<Boolean> done) {
            Thread t = new Thread(() -> {
                boolean ok = work.getAsBoolean();
                Platform.runLater(() -> done.accept(ok));
            }, "Caster action");
            t.setDaemon(true);
            t.start();
        }

        // ---- about page ----

        Node aboutPage() {
            VBox page = new VBox(18);
            page.setPadding(new Insets(24, 28, 28, 28));

            ImageView big = new ImageView(UiKit.logo(128));
            big.setFitWidth(64);
            big.setFitHeight(64);
            VBox head = new VBox(3, UiKit.label("Caster PC Remote", "title-l"),
                    UiKit.wrapped("The PC side of the Caster Android app. It lets the phone control this computer.", "caption"));
            HBox top = new HBox(16, big, head);
            top.setAlignment(Pos.CENTER_LEFT);

            UiKit.Switch darkSwitch = new UiKit.Switch(dark.get());
            darkSwitch.selectedProperty().bindBidirectional(dark);
            HBox themeRow = new HBox(UiKit.label("Dark theme", "title-m"), UiKit.spacer(), darkSwitch);
            themeRow.setAlignment(Pos.CENTER_LEFT);

            String input = client.inputAvailable() ? "Available" : "Not available on this desktop (no mouse/keyboard access)";
            VBox about = UiKit.card(null, null, null, top, themeRow,
                    row("Mouse and keyboard control", input),
                    row("Fast mouse input", "UDP port 45777 (allow Java in the firewall on private networks)"),
                    row("Settings file", "~/.pcoid/caster.json (holds the pairing key; never share it)"));

            VBox tips = UiKit.card("Good to know", null, "info",
                    UiKit.wrapped("\u2022  If the phone cannot find this PC, check that both are on the same Wi-Fi and that the firewall allows Java.", "muted"),
                    UiKit.wrapped("\u2022  Phones set to HTTPS-only in Caster\u2019s sharing settings are not supported: turn HTTPS off there.", "muted"),
                    UiKit.wrapped("\u2022  Screen sharing and mouse control do not work under Wayland. Use an X11 session on Linux.", "muted"),
                    UiKit.wrapped("\u2022  Forgetting the phone here removes its key from this PC. The phone can pair again at any time.", "muted"));
            page.getChildren().addAll(about, tips);
            return page;
        }

        HBox row(String name, String value) {
            Label n = UiKit.label(name, "title-m");
            n.setMinWidth(220);
            Label v = UiKit.wrapped(value, "muted");
            HBox r = new HBox(12, n, v);
            r.setAlignment(Pos.TOP_LEFT);
            return r;
        }

        // ---- wiring ----

        void wireClient() {
            client.onQrPaired(() -> {
                String text = client.qrText();
                Platform.runLater(() -> qrView.setImage(text == null ? null : qrImage(text, 200)));
            });
            String first = client.startQrPairing();
            qrView.setImage(first == null ? null : qrImage(first, 200));
            if (!client.inputAvailable()) {
                Platform.runLater(() -> snackbar.show("Mouse and keyboard control is not available on this desktop."));
            }
            setStatus(settings.isPaired() ? "Connecting…" : "Not paired yet", false);
            checkFirewall();
        }
    }
}
