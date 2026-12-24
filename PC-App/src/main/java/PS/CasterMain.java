package PS;

import PS.caster.CasterApp;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.EventQueue;
import java.awt.SystemTray;
import java.awt.TrayIcon;

/** Starts the Caster PC Remote window and, where the desktop has one, a tray icon. */
public class CasterMain extends Application {

    private static FXTrayIcon trayIcon;
    private static LinuxTray linuxTray;

    @Override
    public void start(Stage stage) {
        // Some Linux desktops (e.g. stock GNOME) have no system tray: run without the icon there.
        if (System.getProperty("os.name").startsWith("Linux")) {
            LinuxDockIcon.register();
            linuxTray = LinuxTray.start(() -> Platform.runLater(() -> {
                stage.setIconified(false);
                stage.show();
                stage.toFront();
            }), () -> Platform.runLater(CasterMain::quit));
        }
        if (linuxTray != null) {
            // the native indicator is up: no second, Java-drawn icon
        } else if (FXTrayIcon.isSupported()) {
            try {
                trayIcon = new FXTrayIcon(stage, CasterMain.class.getResource("/Caster.png"));
                trayIcon.show();
                trayIcon.setTrayIconTooltip("Caster PC Remote");
                MenuItem quit = new MenuItem("Quit Caster");
                quit.setOnAction(e -> quit());
                trayIcon.addMenuItem(quit);
                if (System.getProperty("os.name").startsWith("Linux")) {
                    fitLinuxTrayIcon();
                }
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

    /**
     * Linux trays often give an icon a 16x16 slot while Java draws it at 24x24, which cuts off the right and bottom.
     * Hand over a picture that is already 16x16 and stop Java from stretching it.
     */
    private static void fitLinuxTrayIcon() {
        // queued behind FXTrayIcon.show(), which adds the icon on this same AWT thread
        EventQueue.invokeLater(() -> {
            try {
                java.awt.Image full = ImageIO.read(CasterMain.class.getResource("/Caster.png"));
                java.awt.Image small = new ImageIcon(full.getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH)).getImage();
                for (TrayIcon icon : SystemTray.getSystemTray().getTrayIcons()) {
                    icon.setImageAutoSize(false);
                    icon.setImage(small);
                }
            } catch (Exception e) {
                System.out.println("Caster: could not resize the tray icon: " + e);
            }
        });
    }

    @Override
    public void stop() {
        quit();
    }

    private static void quit() {
        // a System.exit() without hiding the tray icon leaves a ghost icon in the notification area
        try {
            if (linuxTray != null) {
                linuxTray.stop();
            }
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
