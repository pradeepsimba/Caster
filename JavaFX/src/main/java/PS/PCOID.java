package PS;

import PS.helper.ThreadHelper;
import PS.remotecontrolpc.MainScreenController;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.ImageCursor;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import java.io.IOException;
import javafx.scene.control.MenuItem;

public class PCOID extends Application {

    private static Stage stage ;

    /** True when started with {@code --legacy} (or -Dpcoid.legacy=true): the old PCOID phone app's screen. */
    public static boolean legacy;

    public static FXTrayIcon trayIcon;

    @Override
    public void start(Stage stage) throws IOException {
        legacy = Boolean.getBoolean("pcoid.legacy") || getParameters().getRaw().contains("--legacy");
        Parent root = legacy ? FXMLLoader.load(getClass().getResource("MainScreen.fxml")) : null;

        if (trayIcon != null) {
            // restart path: don't leave the previous instance's tray icon behind
            try { trayIcon.hide(); } catch (Exception ignored) { }
            trayIcon = null;
        }
        // Some Linux desktops (e.g. stock GNOME) have no system tray: run without the icon there.
        // Every other use of trayIcon already checks for null.
        if (FXTrayIcon.isSupported()) {
            try {
                trayIcon = new FXTrayIcon(stage, getClass().getResource("cui.png"));
                trayIcon.show();

                trayIcon.setTrayIconTooltip("PCOID - PC Remote Controller.");

                MenuItem menuItemTest = new MenuItem("exit");
                menuItemTest.setOnAction(e -> quit());

                trayIcon.addMenuItem(menuItemTest);
            } catch (Throwable t) {
                System.out.println("PCOID: system tray icon not available: " + t);
                trayIcon = null;
            }
        } else {
            System.out.println("PCOID: no system tray on this desktop, running without the tray icon");
        }
        stage.setTitle("PCOID");
        stage.getIcons().add(new Image("PCOID.png"));
        PCOID.stage = stage;
        if (legacy) {
            stage.setScene(new Scene(root));
            stage.initStyle(StageStyle.UNDECORATED);
            stage.setResizable(false);
            Image image = new Image("cui.png");
            root.setCursor(new ImageCursor(image));
        } else {
            stage.setScene(PS.caster.CasterApp.createScene(stage));
        }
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
            if (legacy) {
                MainScreenController.shutdownResources();
            } else {
                PS.caster.CasterApp.shutdown();
            }
        } catch (Exception ignored) {
        }
        ThreadHelper.stopExecutorService();
        Platform.exit();
        System.exit(0);
    }

    public static void main(String[] args)  {
        launch(args);
    }

    public static Stage getStage() {
        return stage;
    }

    public static void devname(String name){

        if (trayIcon != null) {
            trayIcon.showInfoMessage("PCOID - Connection status.", name);
        }

    }

}