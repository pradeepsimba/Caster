package PS;

import PS.remotecontrolpc.DesktopStatistics;

public class Launcher {
    public static void main(String[] args) {
        // the old PCOID phone app needs its statistics thread; the Caster mode does not
        if (Boolean.getBoolean("pcoid.legacy") || java.util.Arrays.asList(args).contains("--legacy")) {
            DesktopStatistics.start();
        }
        PCOID.main(args);
    }
}
