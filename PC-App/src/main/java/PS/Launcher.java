package PS;

public class Launcher {
    public static void main(String[] args) {
        // The tray library switches Swing to the desktop's look and feel; on Linux that is GTK, which hangs inside
        // the JavaFX thread so the window never opens. Keep Swing's own look and feel there.
        if (System.getProperty("os.name").startsWith("Linux")) {
            System.setProperty("swing.systemlaf", "javax.swing.plaf.metal.MetalLookAndFeel");
        }
        CasterMain.main(args);
    }
}
