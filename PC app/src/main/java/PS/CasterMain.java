package PS;

import PS.caster.CasterApp;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/** Starts the Caster PC Remote window and, where the desktop has one, a tray icon. */
public class CasterMain extends Application {

    private static FXTrayIcon trayIcon;

    @Override
    public void start(Stage stage) {
        // Some Linux desktops (e.g. stock GNOME) have no system tray: run without the icon there.
        if (FXTrayIcon.isSupported()) {
            try {
                trayIcon = new FXTrayIcon(stage, CasterMain.class.getResource("/Caster.png"));
                trayIcon.show();
                trayIcon.setTrayIconTooltip("Caster PC Remote");
                MenuItem quit = new MenuItem("Quit Caster");
                quit.setOnAction(e -> quit());
                trayIcon.addMenuItem(quit);
            } catch (Throwable t) {
                System.out.println("Caster: system tray icon not available: " + t);
                trayIcon = null;
            }
        } else {
            System.out.println("Caster: no system tray on this desktop, running without the tray icon");
        }
        stage.setTitle("Caster PC Remote");
        stage.getIcons().add(new Image("Caster.png"));
        stage.setScene(CasterApp.createScene(stage));
        stage.setOnCloseRequest(e -> quit());
        stage.show();
    }

    @Override
    public void stop() {
        quit();
    }

    private static void quit() {
        // a System.exit() without hiding the tray icon leaves a ghost icon in the notification area
        try {
            if (trayIcon != null) {
                trayIcon.hide();
            }
        } catch (Exception ignored) {
        }
        try {
            CasterApp.shutdown();
        } catch (Exception ignored) {
        }
        Platform.exit();
        System.exit(0);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
