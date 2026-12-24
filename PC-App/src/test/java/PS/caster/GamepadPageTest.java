package PS.caster;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** The Gamepad page is built when the window opens, so building it must work (needs a JavaFX toolkit, skipped without one). */
class GamepadPageTest {

    @Test
    void thePageBuildsWithAKeyButtonForEveryControl() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyRunning) {
            // fine: another test started it
        } catch (Throwable noToolkit) {
            Assumptions.abort("no JavaFX toolkit here: " + noToolkit);
        }
        CasterSettings settings = new CasterSettings(); // never saved: the page only saves when a key is changed
        CasterClient client = new CasterClient(settings, new CasterClient.Listener() {
            public void onStatus(String text, boolean connected) { }
            public void onCommandCount(long total) { }
            public void onNote(String text) { }
        });
        AtomicReference<Node> page = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                page.set(GamepadPage.build(settings, client, text -> { }));
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) {
            fail(failure.get());
        }
        List<Button> keyButtons = new ArrayList<>();
        collect(page.get(), keyButtons);
        List<String> texts = keyButtons.stream().map(Button::getText).toList();
        for (String control : Gamepad.controlNames()) {
            assertTrue(texts.contains(Gamepad.defaultText(control)), "no key button for " + control + " in " + texts);
        }
        client.stop();
    }

    private static void collect(Node node, List<Button> out) {
        if (node instanceof Button b) {
            out.add(b);
        }
        if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
