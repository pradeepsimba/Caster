package PS.remotecontrolpc;

import PS.platform.SystemControl;

import java.io.ObjectOutputStream;

public final class DesktopStatistics {
    private static volatile String applications = "";
    private static volatile String processes = "";

    private DesktopStatistics() {}

    public static void start() {
        Thread thread = new Thread(DesktopStatistics::collect, "PCOID process information");
        thread.setDaemon(true);
        thread.start();
    }

    static void sendApplications() {
        MainScreenController.sendMessageToAndroid("applistpcoid " + applications);
    }

    static void sendProcesses() {
        MainScreenController.sendMessageToAndroid("taskmanagerpcoid " + processes);
    }

    private static void collect() {
        SystemControl system = SystemControl.get();
        applications = system.applications();
        ObjectOutputStream previousClient = null;
        while (!Thread.currentThread().isInterrupted()) {
            // Refresh the RAM total used by the native process-memory calculation.
            system.refreshMemory();
            String latest = system.processes();
            boolean processesChanged = !latest.equals(processes);
            processes = latest;
            ObjectOutputStream client = MainScreenController.objectOutputStream;
            if (client != null && client != previousClient) {
                sendApplications();
                sendProcesses();
            } else if (client != null && processesChanged) {
                sendProcesses();
            }
            previousClient = client;
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
