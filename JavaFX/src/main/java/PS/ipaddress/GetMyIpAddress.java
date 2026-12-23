package PS.ipaddress;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.regex.Pattern;


public class GetMyIpAddress {
    

    private static final Pattern PATTERN = Pattern.compile(
            "\"^\\\\d{1,3}(\\\\.(\\\\d{1,3}(\\\\.(\\\\d{1,3}(\\\\.(\\\\d{1,3})?)?)?)?)?)?\"");
    String ipAddresses[] = new String[10], temp;
    int j = 0;
    
    public static boolean validateIP(final String ip) {
        return PATTERN.matcher(ip).matches();
    }
    
    public boolean validatePort(String portNumber) {
        if ((portNumber != null) && (portNumber.length() >= 4) && (portNumber.matches(".*\\d.*"))) {
            if( (Integer.parseInt(portNumber) > 1023))
                return true;
            else
                return false;
        }
        else 
            return false;
    }
    
    private static boolean looksVirtual(String name) {
        String n = name == null ? "" : name.toLowerCase();
        return n.contains("virtual") || n.contains("vmware") || n.contains("vethernet")
                || n.contains("hyper-v") || n.contains("docker") || n.contains("wsl")
                || n.contains("loopback") || n.contains("tap-") || n.contains("vpn");
    }

    public String[] ipAddress() {
        // physical adapters first, then virtual ones; only IPv4 private (LAN) addresses
        java.util.List<String> real = new java.util.ArrayList<>();
        java.util.List<String> virtual = new java.util.ArrayList<>();
        String vbox = null;
        try {
            Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces();
            while (e != null && e.hasMoreElements()) {
                NetworkInterface n = e.nextElement();
                if (!n.isUp() || n.isLoopback()) {
                    continue;
                }
                String display = n.getDisplayName();
                boolean isVirtual = n.isVirtual() || looksVirtual(display) || looksVirtual(n.getName());
                Enumeration<InetAddress> ee = n.getInetAddresses();
                while (ee.hasMoreElements()) {
                    InetAddress i = ee.nextElement();
                    if (!(i instanceof java.net.Inet4Address) || i.isLoopbackAddress() || !i.isSiteLocalAddress()) {
                        continue;
                    }
                    String host = i.getHostAddress();
                    if (display != null && display.toLowerCase().contains("virtualbox")) {
                        if (vbox == null) {
                            vbox = host;
                        }
                    } else if (isVirtual) {
                        virtual.add(host);
                    } else {
                        real.add(host);
                    }
                }
            }
        } catch (Exception exception) {
            exception.printStackTrace();
        }
        java.util.List<String> all = new java.util.ArrayList<>(real);
        all.addAll(virtual);
        // slot 1 is what the "VirtualBox Host-Only" button shows
        if (vbox != null) {
            all.add(Math.min(1, all.size()), vbox);
        }
        String[] result = new String[10];
        for (int k = 0; k < all.size() && k < result.length; k++) {
            result[k] = all.get(k);
        }
        if (result[0] == null) {
            result[0] = "127.0.0.1";
        }
        return result;
    }

    public static void main(String args[]) {
        new GetMyIpAddress().ipAddress();
    }

}