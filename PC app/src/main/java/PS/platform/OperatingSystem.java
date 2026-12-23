package PS.platform;

import java.util.Locale;

/** The desktop operating systems Caster knows how to control. */
public enum OperatingSystem {
    WINDOWS, MAC, LINUX, OTHER;

    private static final OperatingSystem CURRENT = detect(System.getProperty("os.name", ""));

    public static OperatingSystem current() {
        return CURRENT;
    }

    static OperatingSystem detect(String osName) {
        String n = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (n.contains("win")) {
            return WINDOWS;
        }
        if (n.contains("mac") || n.contains("darwin")) {
            return MAC;
        }
        if (n.contains("linux") || n.contains("nix") || n.contains("bsd")) {
            return LINUX;
        }
        return OTHER;
    }
}
