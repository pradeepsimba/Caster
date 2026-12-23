package PS.platform;

import java.io.File;

/**
 * Where PCOID keeps its small per-user files (the game-pad mappings {@code player1.json ... player6.json}).
 *
 * <p>Windows keeps the historic behaviour: the file sits in the current directory, which is the install
 * directory of the packaged app (or the project root with {@code gradlew run}). On Linux and macOS the
 * working directory is not a usable place: a macOS {@code .app} started from Finder runs in {@code /}, and
 * an app installed from a .deb lives in a read-only {@code /opt} folder. There the files go to
 * {@code ~/.pcoid/}.
 */
public final class AppFiles {
    private AppFiles() {}

    public static File file(String name) {
        if (OperatingSystem.current() == OperatingSystem.WINDOWS) {
            return new File(name);
        }
        File dir = new File(System.getProperty("user.home", "."), ".pcoid");
        // if this fails the caller's FileWriter/FileReader reports the real problem
        dir.mkdirs();
        return new File(dir, name);
    }
}
