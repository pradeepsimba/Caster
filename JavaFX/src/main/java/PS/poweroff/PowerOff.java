package PS.poweroff;

import PS.platform.SystemControl;

/** Power actions for the PC. The OS-specific work lives in {@link SystemControl}. */
public class PowerOff {
    private final SystemControl control = SystemControl.get();

    public void shutdown() {
        control.shutdown();
        System.out.println("shutdown");
    }

    public void restart() {
        control.restart();
    }

    public void suspend() {
        control.sleep();
    }

    public void lock() {
        control.lock();
    }

    public static void main(String args[]) {
        PowerOff powerOff = new PowerOff();
        powerOff.lock();
    }
}
