package PS.caster;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.SnapshotParameters;
import javafx.util.Duration;

import java.util.Map;

/** The small building blocks of the window (cards, icons, switch, snackbar), styled by caster.css. */
final class UiKit {
    private UiKit() {}

    // Material "outlined" icon paths, 24x24 view box.
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("gamepad", "M15 7.5V2H9v5.5l3 3 3-3zM7.5 9H2v6h5.5l3-3-3-3zM9 16.5V22h6v-5.5l-3-3-3 3zM16.5 9l-3 3 3 3H22V9h-5.5z"),
            Map.entry("phone", "M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z"),
            Map.entry("tune", "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"),
            Map.entry("share", "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92 1.61 0 2.92-1.31 2.92-2.92s-1.31-2.92-2.92-2.92z"),
            Map.entry("info", "M11 7h2v2h-2zm0 4h2v6h-2zm1-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"),
            Map.entry("search", "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"),
            Map.entry("clipboard", "M19 2h-4.18C14.4.84 13.3 0 12 0c-1.3 0-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm7 18H5V4h2v3h10V4h2v16z"),
            Map.entry("upload", "M9 16h6v-6h4l-7-7-7 7h4zm-4 2h14v2H5z"),
            Map.entry("qr", "M3 11h8V3H3v8zm2-6h4v4H5V5zM3 21h8v-8H3v8zm2-6h4v4H5v-4zm8-12v8h8V3h-8zm6 6h-4V5h4v4zm0 10h2v2h-2zm-6-6h2v2h-2zm2 2h2v2h-2zm-2 2h2v2h-2zm2 2h2v2h-2zm2-2h2v2h-2zm0-4h2v2h-2zm2 2h2v2h-2z"),
            Map.entry("mouse", "M13 1.07V9h7c0-4.08-3.05-7.44-7-7.93zM4 15c0 4.42 3.58 8 8 8s8-3.58 8-8v-4H4v4zm7-13.93C7.05 1.56 4 4.92 4 9h7V1.07z"),
            Map.entry("keyboard", "M20 5H4c-1.1 0-1.99.9-1.99 2L2 17c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z"),
            Map.entry("screen", "M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"),
            Map.entry("camera", "M9.4 10.5l4.77-8.26C13.47 2.09 12.75 2 12 2c-2.4 0-4.6.85-6.32 2.25l3.66 6.35.06-.1zM21.54 9c-.92-2.92-3.15-5.26-6-6.34L11.88 9h9.66zm.26 1h-7.49l.29.5 4.76 8.25C21 16.97 22 14.61 22 12c0-.69-.07-1.35-.2-2zM8.54 12l-3.9-6.75C3.01 7.03 2 9.39 2 12c0 .69.07 1.35.2 2h7.49l-1.15-2zm-6.08 3c.92 2.92 3.15 5.26 6 6.34L12.12 15H2.46zm11.27 0l-3.9 6.76c.7.15 1.42.24 2.17.24 2.4 0 4.6-.85 6.32-2.25l-3.66-6.35-.93 1.6z"),
            Map.entry("tasks", "M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z"),
            Map.entry("apps", "M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z"),
            Map.entry("sun", "M6.76 4.84l-1.8-1.79-1.41 1.41 1.79 1.79 1.42-1.41zM4 10.5H1v2h3v-2zm9-9.95h-2V3.5h2V.55zm7.45 3.91l-1.41-1.41-1.79 1.79 1.41 1.41 1.79-1.79zm-3.21 13.7l1.79 1.8 1.41-1.41-1.8-1.79-1.4 1.4zM20 10.5v2h3v-2h-3zm-8-5c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6-2.69-6-6-6zm-1 16.95h2V19.5h-2v2.95zm-7.45-3.91l1.41 1.41 1.79-1.8-1.41-1.41-1.79 1.8z"),
            Map.entry("moon", "M9.37 5.51c-.18.64-.27 1.31-.27 1.99 0 4.08 3.32 7.4 7.4 7.4.68 0 1.35-.09 1.99-.27C17.45 17.19 14.93 19 12 19c-3.86 0-7-3.14-7-7 0-2.93 1.81-5.45 4.37-6.49zM12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36-.98 1.37-2.58 2.26-4.4 2.26-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 2.26-4.4-.44-.06-.9-.1-1.36-.1z"),
            Map.entry("warning", "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"),
            Map.entry("check", "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"),
            Map.entry("link", "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z"),
            Map.entry("power", "M13 3h-2v10h2V3zm4.83 2.17l-1.42 1.42C17.99 7.86 19 9.81 19 12c0 3.87-3.13 7-7 7s-7-3.13-7-7c0-2.19 1.01-4.14 2.58-5.42L6.17 5.17C4.23 6.82 3 9.26 3 12c0 4.97 4.03 9 9 9s9-4.03 9-9c0-2.74-1.23-5.18-3.17-6.83z"));

    static Node icon(String name, double size, String... styleClasses) {
        SVGPath p = new SVGPath();
        p.setContent(ICONS.getOrDefault(name, ICONS.get("info")));
        p.getStyleClass().add("icon");
        p.getStyleClass().addAll(styleClasses);
        double s = size / 24.0;
        p.setScaleX(s);
        p.setScaleY(s);
        StackPane box = new StackPane(new Group(p));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }

    static Label label(String text, String... styleClasses) {
        Label l = new Label(text);
        l.getStyleClass().addAll(styleClasses);
        return l;
    }

    static Label wrapped(String text, String... styleClasses) {
        Label l = label(text, styleClasses);
        l.setWrapText(true);
        return l;
    }

    static Button button(String text, String style, String iconName) {
        Button b = new Button(text);
        b.getStyleClass().add(style);
        if (iconName != null) {
            b.setGraphic(icon(iconName, 18));
        }
        return b;
    }

    /** A titled card with an optional round icon, as on the phone's screens. */
    static VBox card(String title, String subtitle, String iconName, Node... content) {
        VBox body = new VBox(14);
        body.getStyleClass().add("card");
        body.setPadding(new Insets(20));
        if (title != null) {
            HBox head = new HBox(12);
            head.setAlignment(Pos.CENTER_LEFT);
            if (iconName != null) {
                StackPane ic = new StackPane(icon(iconName, 20, "icon-primary"));
                ic.getStyleClass().add("icon-circle");
                ic.setMinSize(40, 40);
                ic.setPrefSize(40, 40);
                ic.setMaxSize(40, 40);
                head.getChildren().add(ic);
            }
            VBox t = new VBox(2, label(title, "title-m"));
            if (subtitle != null) {
                t.getChildren().add(wrapped(subtitle, "caption"));
            }
            head.getChildren().add(t);
            body.getChildren().add(head);
        }
        body.getChildren().addAll(content);
        return body;
    }

    static HBox chip(String text, String iconName, boolean on) {
        HBox c = new HBox(7, icon(iconName, 16), label(text));
        c.getStyleClass().addAll("chip", on ? "on" : "off");
        c.setAlignment(Pos.CENTER_LEFT);
        return c;
    }

    static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    /** The Caster logo, drawn like the phone's launcher icon: gradient tile, play triangle and two signal waves. */
    static Image logo(int size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext g = c.getGraphicsContext2D();
        g.setFill(new LinearGradient(0.1, 0.05, 0.95, 0.95, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#4F46E5")), new Stop(0.55, Color.web("#3B82F6")), new Stop(1, Color.web("#0EA5E9"))));
        g.fillRoundRect(0, 0, size, size, size * 0.42, size * 0.42);
        // the phone's drawing uses a 108 unit grid; centre its content and make it fill the tile
        g.translate(size / 2.0, size / 2.0);
        double k = size / 108.0 * 1.3;
        g.scale(k, k);
        g.translate(-54, -54);
        g.setLineWidth(5);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        g.setStroke(Color.WHITE);
        g.setFill(Color.WHITE);
        double[] xs = {29.5, 29.5, 53.5};
        double[] ys = {40, 68, 54};
        g.fillPolygon(xs, ys, 3);
        g.strokePolygon(xs, ys, 3);
        // wave 1: from (63.5,45) to (63.5,63), radius 12; wave 2: from (71.5,38) to (71.5,70), radius 22
        wave(g, 63.5, 54, 12, 9, Color.WHITE);
        wave(g, 71.5, 54, 22, 16, Color.color(1, 1, 1, 0.7));
        WritableImage img = new WritableImage(size, size);
        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        c.snapshot(sp, img);
        return img;
    }

    /** An arc of the given radius whose chord is vertical, half-length {@code half}, bulging to the right. */
    private static void wave(GraphicsContext g, double endX, double cy, double r, double half, Color color) {
        double cx = endX - Math.sqrt(r * r - half * half);
        double a = Math.toDegrees(Math.asin(half / r));
        g.setStroke(color);
        g.strokeArc(cx - r, cy - r, 2 * r, 2 * r, -a, 2 * a, javafx.scene.shape.ArcType.OPEN);
    }

    /** On/off switch in the phone's Material style. */
    static final class Switch extends StackPane {
        private final BooleanProperty selected = new SimpleBooleanProperty();
        private final Region track = new Region();
        private final Circle thumb = new Circle(9);

        Switch(boolean initial) {
            track.getStyleClass().add("switch-track");
            track.setMinSize(46, 26);
            track.setPrefSize(46, 26);
            track.setMaxSize(46, 26);
            thumb.getStyleClass().add("switch-thumb");
            thumb.setMouseTransparent(true);
            getChildren().addAll(track, thumb);
            setAlignment(Pos.CENTER_LEFT);
            setMaxSize(46, 26);
            setFocusTraversable(true);
            setCursor(javafx.scene.Cursor.HAND);
            selected.addListener((o, a, b) -> render(true));
            setOnMouseClicked(e -> selected.set(!selected.get()));
            setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER) {
                    selected.set(!selected.get());
                    e.consume();
                }
            });
            selected.set(initial);
            render(false);
        }

        BooleanProperty selectedProperty() {
            return selected;
        }

        private void render(boolean animate) {
            boolean on = selected.get();
            track.getStyleClass().remove("on");
            if (on) {
                track.getStyleClass().add("on");
            }
            double target = on ? 24 : 4; // the thumb is 18 px wide, the track 46
            if (animate) {
                TranslateTransition t = new TranslateTransition(Duration.millis(140), thumb);
                t.setToX(target);
                t.play();
            } else {
                thumb.setTranslateX(target);
            }
        }
    }

    /** A message that floats up from the bottom of the window for a few seconds. */
    static final class Snackbar extends StackPane {
        private final Label text = new Label();
        private final HBox bar = new HBox(text);
        private PauseTransition hide;

        Snackbar() {
            bar.getStyleClass().add("snackbar");
            bar.setAlignment(Pos.CENTER_LEFT);
            bar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            text.setWrapText(true);
            text.setMaxWidth(520);
            setPickOnBounds(false);
            setAlignment(Pos.BOTTOM_CENTER);
            setPadding(new Insets(0, 20, 22, 20));
            getChildren().add(bar);
            bar.setOpacity(0);
            bar.setMouseTransparent(true);
        }

        void show(String message) {
            text.setText(message);
            FadeTransition in = new FadeTransition(Duration.millis(160), bar);
            in.setToValue(1);
            in.play();
            if (hide != null) {
                hide.stop();
            }
            hide = new PauseTransition(Duration.seconds(4.5));
            hide.setOnFinished(e -> {
                FadeTransition out = new FadeTransition(Duration.millis(260), bar);
                out.setToValue(0);
                out.play();
            });
            hide.play();
        }
    }
}
