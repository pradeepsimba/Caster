package PS.caster;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The "Gamepad" page: which key each button of the phone's game controller presses. Click a key button and press the
 * key (or a combination such as Ctrl+C) you want; a game can have its own keys (matched with the name of the layout
 * the phone has open) and everything else uses the "All games" keys. Changes are saved and used at once.
 */
final class GamepadPage {
    private GamepadPage() {}

    private static final String ALL = "All games";
    private static final String[] STYLES = {"generic", "xbox", "playstation", "nintendo"};
    private static final String[] STYLE_NAMES = {"Generic", "Xbox", "PlayStation 5", "Nintendo"};

    // The names of the controls in the order of Gamepad.controlNames(), per style.
    private static final String[][] LABELS = {
            {"D-pad up", "D-pad down", "D-pad left", "D-pad right", "Triangle (top)", "Cross (bottom)", "Square (left)",
                    "Circle (right)", "L1", "L2", "R1", "R2", "Select", "Start", "L3 (left stick press)",
                    "R3 (right stick press)", "Left stick up", "Left stick down", "Left stick left", "Left stick right"},
            {"D-pad up", "D-pad down", "D-pad left", "D-pad right", "Y (top)", "A (bottom)", "X (left)",
                    "B (right)", "LB", "LT", "RB", "RT", "View", "Menu", "LS (left stick press)",
                    "RS (right stick press)", "Left stick up", "Left stick down", "Left stick left", "Left stick right"},
            {"D-pad up", "D-pad down", "D-pad left", "D-pad right", "\u25B3 Triangle (top)", "\u2715 Cross (bottom)",
                    "\u25A1 Square (left)", "\u25CB Circle (right)", "L1", "L2", "R1", "R2", "Create", "Options",
                    "L3 (left stick press)", "R3 (right stick press)", "Left stick up", "Left stick down",
                    "Left stick left", "Left stick right"},
            {"D-pad up", "D-pad down", "D-pad left", "D-pad right", "X (top)", "B (bottom)", "Y (left)",
                    "A (right)", "L", "ZL", "R", "ZR", "\u2212 (minus)", "+ (plus)", "Left stick press",
                    "Right stick press", "Left stick up", "Left stick down", "Left stick left", "Left stick right"},
    };

    /** The text the settings file uses for a key the user pressed ({@code "CTRL"}, {@code "A"}, {@code "5"} ...), or null. */
    static String keyName(KeyCode c) {
        if (c == null) {
            return null;
        }
        String name = switch (c) {
            case CONTROL -> "CTRL";
            case ESCAPE -> "ESC";
            case WINDOWS, META -> "WIN";
            case CAPS -> "CAPS_LOCK";
            default -> c.name().startsWith("DIGIT") ? c.name().substring(5) : c.name();
        };
        return Gamepad.codeFor(name) > 0 ? name : null;
    }

    private static boolean isModifier(KeyCode c) {
        return c == KeyCode.CONTROL || c == KeyCode.SHIFT || c == KeyCode.ALT || c == KeyCode.WINDOWS || c == KeyCode.META;
    }

    static Node build(CasterSettings settings, CasterClient client, Consumer<String> toast) {
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 28, 28, 28));

        ComboBox<String> style = new ComboBox<>();
        style.getItems().addAll(STYLE_NAMES);
        int styleIndex = java.util.Arrays.asList(STYLES).indexOf(settings.gamepadStyle);
        style.getSelectionModel().select(Math.max(styleIndex, 0));

        ComboBox<String> game = new ComboBox<>();
        game.setMinWidth(190);
        TextField newGame = new TextField();
        newGame.setPromptText("Add a game (the layout's name)");
        newGame.setPrefColumnCount(16);
        Button add = UiKit.button("Add", "btn-tonal", "check");
        Button remove = UiKit.button("Remove game", "btn-outline", null);
        Label note = UiKit.wrapped("", "caption");
        VBox rows = new VBox(6);

        Runnable[] refresh = new Runnable[1];

        Runnable refreshGames = () -> {
            Set<String> names = new LinkedHashSet<>();
            names.add(ALL);
            List<String> more = new ArrayList<>(client.seenGamepadLayouts());
            if (settings.gamepadProfiles != null) {
                more.addAll(settings.gamepadProfiles.keySet());
            }
            more.sort(String.CASE_INSENSITIVE_ORDER);
            for (String n : more) {
                if (names.stream().noneMatch(x -> x.equalsIgnoreCase(n))) {
                    names.add(n);
                }
            }
            String keep = game.getValue();
            game.getItems().setAll(names);
            game.setValue(keep != null && names.contains(keep) ? keep : ALL);
        };

        refresh[0] = () -> {
            String scope = game.getValue() == null ? ALL : game.getValue();
            boolean all = scope.equals(ALL);
            remove.setDisable(all);
            note.setText(all
                    ? "These keys are used for every game that has no keys of its own."
                    : "Keys for \u201C" + scope + "\u201D, used while the phone has a layout with this name open. Buttons you leave alone use the \u201CAll games\u201D key.");
            rows.getChildren().clear();
            String[] labels = LABELS[Math.max(style.getSelectionModel().getSelectedIndex(), 0)];
            List<String> controls = Gamepad.controlNames();
            for (int i = 0; i < controls.size(); i++) {
                rows.getChildren().add(row(settings, client, toast, controls.get(i), labels[i], scope, refresh[0]));
            }
        };

        style.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
            if (b.intValue() >= 0) {
                settings.gamepadStyle = STYLES[b.intValue()];
                settings.save();
                refresh[0].run();
            }
        });
        game.valueProperty().addListener((o, a, b) -> refresh[0].run());
        game.setOnShowing(e -> refreshGames.run());
        add.setOnAction(e -> {
            String name = newGame.getText() == null ? "" : newGame.getText().trim();
            if (name.isEmpty() || name.length() > 40 || name.equalsIgnoreCase(ALL)) {
                toast.accept("Type the name of the game layout (up to 40 letters)");
                return;
            }
            if (settings.gamepadProfiles == null) {
                settings.gamepadProfiles = new HashMap<>();
            }
            if (settings.gamepadProfiles.keySet().stream().noneMatch(k -> k.equalsIgnoreCase(name))) {
                settings.gamepadProfiles.put(name, new HashMap<>());
                settings.save();
            }
            newGame.clear();
            refreshGames.run();
            game.getItems().stream().filter(n -> n.equalsIgnoreCase(name)).findFirst().ifPresent(game::setValue);
        });
        remove.setOnAction(e -> {
            String scope = game.getValue();
            if (scope != null && !scope.equals(ALL) && settings.gamepadProfiles != null) {
                settings.gamepadProfiles.keySet().removeIf(k -> k.equalsIgnoreCase(scope));
                settings.save();
                client.applyGamepadSettings();
                refreshGames.run();
                game.setValue(ALL);
                toast.accept("Removed the keys for " + scope);
            }
        });

        refreshGames.run();
        refresh[0].run();

        HBox top = new HBox(10, UiKit.label("Buttons named like", "caption"), style, UiKit.label("Keys for", "caption"), game);
        top.setAlignment(Pos.CENTER_LEFT);
        HBox addRow = new HBox(10, newGame, add, UiKit.spacer(), remove);
        addRow.setAlignment(Pos.CENTER_LEFT);
        Label hint = UiKit.wrapped("Click a key button, then press the key or combination you want (for example Ctrl+C). "
                + "A game that only accepts a real Xbox controller cannot see this: it sees a keyboard and mouse.", "caption");
        VBox keys = UiKit.card("Game controller keys", "What each button of the phone's controller presses on this PC.", "gamepad",
                top, addRow, note, hint, rows);

        // right stick / tilt as mouse
        int speed = settings.gamepadMouseSpeed >= Gamepad.MIN_MOUSE_SPEED && settings.gamepadMouseSpeed <= Gamepad.MAX_MOUSE_SPEED
                ? settings.gamepadMouseSpeed : Gamepad.DEFAULT_MOUSE_SPEED;
        Slider slider = new Slider(Gamepad.MIN_MOUSE_SPEED, Gamepad.MAX_MOUSE_SPEED, speed);
        slider.setBlockIncrement(2);
        HBox.setHgrow(slider, Priority.ALWAYS);
        Label speedText = UiKit.label(String.valueOf(speed), "caption");
        slider.valueProperty().addListener((o, a, b) -> {
            speedText.setText(String.valueOf(b.intValue()));
            if (!slider.isValueChanging()) {
                settings.gamepadMouseSpeed = b.intValue();
                settings.save();
                client.applyGamepadSettings();
            }
        });
        slider.valueChangingProperty().addListener((o, was, now) -> {
            if (!now) {
                settings.gamepadMouseSpeed = (int) slider.getValue();
                settings.save();
                client.applyGamepadSettings();
            }
        });
        HBox speedRow = new HBox(12, UiKit.label("Slow", "caption"), slider, UiKit.label("Fast", "caption"), speedText);
        speedRow.setAlignment(Pos.CENTER_LEFT);
        VBox mouse = UiKit.card("Mouse speed", "How fast the controller's right stick (and the phone's tilt-to-mouse) moves the pointer in games.",
                "mouse", speedRow);

        page.getChildren().addAll(keys, mouse);
        return page;
    }

    /** The key a control has in {@code scope} ({@code ALL} or a game): its own choice, else the all-games one, else the default. */
    private static HBox row(CasterSettings settings, CasterClient client, Consumer<String> toast, String control, String label,
                            String scope, Runnable refresh) {
        boolean all = scope.equals(ALL);
        Map<String, String> own = scopeMap(settings, scope, false);
        String custom = own == null ? null : own.get(control);
        String inherited = all || settings.gamepadKeys == null ? null : settings.gamepadKeys.get(control);
        String shown = custom != null ? custom : inherited != null ? inherited : Gamepad.defaultText(control);

        Label name = UiKit.label(label);
        name.setMinWidth(190);
        Button key = UiKit.button(shown, custom != null ? "btn-tonal" : "btn-outline", null);
        key.setMinWidth(170);

        Consumer<String> save = text -> {
            if (Gamepad.codesFor(text) == null) {
                toast.accept("That key is not supported");
                refresh.run();
                return;
            }
            scopeMap(settings, scope, true).put(control, text);
            settings.save();
            client.applyGamepadSettings();
            refresh.run();
        };

        key.setOnAction(e -> {
            if (key.getProperties().get("capture") == null) {
                capture(key, shown, save);
            }
        });

        MenuButton mouse = new MenuButton("Mouse");
        mouse.getStyleClass().add("btn-outline");
        for (String[] m : new String[][]{{"Left button", "MOUSE1"}, {"Right button", "MOUSE2"}, {"Middle button", "MOUSE3"}}) {
            MenuItem item = new MenuItem(m[0]);
            item.setOnAction(e -> save.accept(m[1]));
            mouse.getItems().add(item);
        }

        Button reset = UiKit.button("Reset", "btn-outline", null);
        reset.setVisible(custom != null);
        reset.setManaged(custom != null);
        reset.setOnAction(e -> {
            Map<String, String> m = scopeMap(settings, scope, false);
            if (m != null) {
                m.remove(control);
                settings.save();
                client.applyGamepadSettings();
            }
            refresh.run();
        });

        HBox row = new HBox(10, name, key, mouse, reset);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Map<String, String> scopeMap(CasterSettings s, String scope, boolean create) {
        if (scope.equals(ALL)) {
            if (s.gamepadKeys == null && create) {
                s.gamepadKeys = new HashMap<>();
            }
            return s.gamepadKeys;
        }
        if (s.gamepadProfiles == null) {
            if (!create) {
                return null;
            }
            s.gamepadProfiles = new HashMap<>();
        }
        for (Map.Entry<String, Map<String, String>> e : s.gamepadProfiles.entrySet()) {
            if (e.getKey().equalsIgnoreCase(scope)) {
                if (e.getValue() == null && create) {
                    e.setValue(new HashMap<>());
                }
                return e.getValue();
            }
        }
        if (!create) {
            return null;
        }
        Map<String, String> made = new HashMap<>();
        s.gamepadProfiles.put(scope, made);
        return made;
    }

    /**
     * Waits for the next key on {@code button}: a key (with the modifiers held at that moment) ends it at once; a
     * modifier pressed and let go on its own is the answer too. Clicking away cancels.
     */
    private static void capture(Button button, String before, Consumer<String> done) {
        List<String> mods = new ArrayList<>();
        boolean[] finished = {false};
        button.setText("Press a key\u2026");
        button.requestFocus();

        // Filters, so the button's own handling of Space/Enter never sees these keys.
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> pressed = e -> {
            e.consume();
            if (finished[0]) {
                return;
            }
            KeyCode c = e.getCode();
            String name = keyName(c);
            if (isModifier(c)) {
                if (name != null && !mods.contains(name)) {
                    mods.add(name);
                }
                button.setText(String.join("+", mods) + "+\u2026");
                return;
            }
            finish(button, finished);
            if (name == null) {
                done.accept("?"); // not a key the PC side knows: the caller says so
                return;
            }
            List<String> all = new ArrayList<>(mods);
            all.add(name);
            done.accept(String.join("+", all));
        };
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> released = e -> {
            e.consume();
            if (!finished[0] && isModifier(e.getCode()) && !mods.isEmpty()) {
                finish(button, finished);
                done.accept(String.join("+", mods));
            }
        };
        javafx.beans.value.ChangeListener<Boolean> lost = (o, was, now) -> {
            if (!now && !finished[0]) {
                finish(button, finished);
                button.setText(before);
            }
        };
        button.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, pressed);
        button.addEventFilter(javafx.scene.input.KeyEvent.KEY_RELEASED, released);
        button.focusedProperty().addListener(lost);
        button.getProperties().put("capture", new Object[]{pressed, released, lost});
    }

    @SuppressWarnings("unchecked")
    private static void finish(Button button, boolean[] finished) {
        finished[0] = true;
        Object[] parts = (Object[]) button.getProperties().remove("capture");
        if (parts != null) {
            button.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, (javafx.event.EventHandler<javafx.scene.input.KeyEvent>) parts[0]);
            button.removeEventFilter(javafx.scene.input.KeyEvent.KEY_RELEASED, (javafx.event.EventHandler<javafx.scene.input.KeyEvent>) parts[1]);
            button.focusedProperty().removeListener((javafx.beans.value.ChangeListener<Boolean>) parts[2]);
        }
    }
}
