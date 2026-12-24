package PS;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * GNOME's dock names a window and picks its icon from a .desktop file, not from the window itself; without one it shows
 * a gear and "PS.CasterMain". An installed package brings its own entry, so this writes one only for other ways of
 * running ({@code gradlew run}).
 */
final class LinuxDockIcon {

    private LinuxDockIcon() {
    }

    static void register() {
        Path data = Path.of(System.getProperty("user.home"), ".local", "share");
        Path entry = data.resolve("applications/PS.CasterMain.desktop");
        try {
            if (installed()) {
                Files.deleteIfExists(entry);
                return;
            }
            Path icon = data.resolve("caster-pc-remote/Caster.png");
            Files.createDirectories(icon.getParent());
            Files.createDirectories(entry.getParent());
            try (InputStream in = LinuxDockIcon.class.getResourceAsStream("/Caster.png")) {
                Files.copy(in, icon, StandardCopyOption.REPLACE_EXISTING);
            }
            // NoDisplay: it only describes the window, it is not a launcher for the application menu
            Files.writeString(entry, String.join("\n",
                    "[Desktop Entry]",
                    "Type=Application",
                    "Name=Caster PC Remote",
                    "Icon=" + icon,
                    "Exec=true",
                    "StartupWMClass=PS.CasterMain",
                    "NoDisplay=true",
                    ""));
        } catch (IOException e) {
            System.out.println("Caster: could not set the dock icon: " + e);
        }
    }

    private static boolean installed() throws IOException {
        Path system = Path.of("/usr/share/applications");
        if (!Files.isDirectory(system)) {
            return false;
        }
        try (DirectoryStream<Path> found = Files.newDirectoryStream(system, "caster-pc-remote*.desktop")) {
            return found.iterator().hasNext();
        }
    }
}
