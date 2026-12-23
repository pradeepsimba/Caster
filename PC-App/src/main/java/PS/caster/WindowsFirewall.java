package PS.caster;

import PS.platform.OperatingSystem;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Windows Firewall, the usual reason a paired phone cannot move the mouse: on a "Public" network (what Windows 11
 * calls most new Wi-Fi networks, including a phone's hotspot) inbound traffic is blocked unless the program has an
 * allow rule, and the rule belongs to one exact program path. Clicking "Cancel" on the Windows prompt even creates
 * a Block rule, and Block beats Allow.
 *
 * <p>{@link #check()} looks (no administrator rights needed); {@link #repair()} removes Block rules of this program
 * and adds inbound allow rules for UDP and TCP, after one Windows administrator prompt. The commands go to an
 * elevated PowerShell on its command line (no script file another program could change before it runs).
 */
final class WindowsFirewall {
    private WindowsFirewall() {}

    static final String RULE_NAME = "Caster PC Remote";

    enum Status {
        /** An inbound allow rule covers this program on the networks in use. */
        OK,
        /** No inbound allow rule for this program (Windows blocks it on Public networks). */
        MISSING,
        /** A Block rule exists for this program. */
        BLOCKED,
        /** Not Windows, or the check could not run. */
        UNKNOWN
    }

    static boolean supported() {
        return OperatingSystem.current() == OperatingSystem.WINDOWS;
    }

    /** The program Windows sees as the owner of this app's sockets ({@code Caster.exe}, or {@code java.exe} in dev). */
    static String program() {
        return ProcessHandle.current().info().command().orElse(null);
    }

    /** A plain absolute path to an .exe: the only kind we put into a firewall rule. */
    static boolean validProgram(String p) {
        return p != null && p.length() < 600 && p.matches("(?i)[a-z]:\\\\[^\\x00-\\x1F\"]+\\.exe");
    }

    /** PowerShell single-quoted string literal. */
    static String quote(String s) {
        return "'" + s.replace("'", "''") + "'";
    }

    /** Prints OK, MISSING or BLOCKED for {@code program}. */
    static String checkScript(String program) {
        return String.join("\n",
                "$ProgressPreference = 'SilentlyContinue'",
                "$ErrorActionPreference = 'Stop'",
                "$p = " + quote(program),
                "$apps = @(Get-NetFirewallApplicationFilter | Where-Object { $_.Program -ieq $p })",
                "$rules = @($apps | Get-NetFirewallRule | Where-Object { $_.Enabled -eq 'True' -and $_.Direction -eq 'Inbound' })",
                "if (@($rules | Where-Object { $_.Action -eq 'Block' }).Count -gt 0) { 'BLOCKED'; exit }",
                "$cats = @(Get-NetConnectionProfile | ForEach-Object { if ($_.NetworkCategory -eq 'DomainAuthenticated') { 'Domain' } else { [string]$_.NetworkCategory } })",
                "$ok = $false",
                "foreach ($r in @($rules | Where-Object { $_.Action -eq 'Allow' })) {",
                "  $proto = [string]($r | Get-NetFirewallPortFilter).Protocol",
                "  $prof = [string]$r.Profile",
                "  $covers = ($prof -match 'Any') -or (@($cats | Where-Object { $prof -notmatch $_ }).Count -eq 0)",
                "  if (($proto -eq 'UDP' -or $proto -eq 'Any') -and $covers) { $ok = $true }",
                "}",
                "if ($ok) { 'OK' } else { 'MISSING' }");
    }

    /** Runs elevated: drops this program's Block rules, then adds our inbound allow rules (UDP and TCP, any network). */
    static String repairScript(String program) {
        return String.join("\n",
                "$ProgressPreference = 'SilentlyContinue'",
                "$p = " + quote(program),
                "$apps = @(Get-NetFirewallApplicationFilter | Where-Object { $_.Program -ieq $p })",
                "if ($apps.Count -gt 0) {", // only ever this program's rules, never "all rules" by accident
                "  $apps | Get-NetFirewallRule | Where-Object { $_.Action -eq 'Block' } | Remove-NetFirewallRule",
                "}",
                "Get-NetFirewallRule -DisplayName " + quote(RULE_NAME) + " -ErrorAction SilentlyContinue | Remove-NetFirewallRule",
                "foreach ($proto in 'UDP', 'TCP') {",
                "  New-NetFirewallRule -DisplayName " + quote(RULE_NAME) + " -Direction Inbound -Action Allow -Program $p"
                        + " -Protocol $proto -Profile Any | Out-Null",
                "}");
    }

    /** {@code -EncodedCommand} wants the script as base64 of UTF-16LE. */
    static String encode(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    /** What the rules say for this app; blocks for a second or two, so call it off the window's thread. */
    static Status check() {
        String program = program();
        if (!supported() || !validProgram(program)) {
            return Status.UNKNOWN;
        }
        try {
            return parse(run(60, "-EncodedCommand", encode(checkScript(program))));
        } catch (Exception e) {
            return Status.UNKNOWN;
        }
    }

    /** The verdict line in PowerShell's output (it may add progress noise around it). */
    static Status parse(String output) {
        if (output != null) {
            for (String line : output.split("\\R")) {
                switch (line.trim()) {
                    case "OK" -> { return Status.OK; }
                    case "MISSING" -> { return Status.MISSING; }
                    case "BLOCKED" -> { return Status.BLOCKED; }
                    default -> { }
                }
            }
        }
        return Status.UNKNOWN;
    }

    /**
     * Shows the Windows administrator prompt and fixes the rules. Returns true if the rules are fine afterwards
     * (false if the user said no to the prompt or Windows refused). Call it off the window's thread.
     */
    static boolean repair() {
        String program = program();
        if (!supported() || !validProgram(program)) {
            return false;
        }
        String outer = "Start-Process -FilePath 'powershell.exe' -Verb RunAs -Wait -WindowStyle Hidden -ArgumentList "
                + "'-NoProfile','-ExecutionPolicy','Bypass','-EncodedCommand','" + encode(repairScript(program)) + "'";
        try {
            run(180, "-EncodedCommand", encode(outer));
        } catch (Exception e) {
            return false; // cancelled at the prompt, or no PowerShell
        }
        return check() == Status.OK;
    }

    private static String run(int timeoutSec, String... psArgs) throws Exception {
        String[] cmd = new String[5 + psArgs.length];
        cmd[0] = "powershell.exe";
        cmd[1] = "-NoProfile";
        cmd[2] = "-NonInteractive";
        cmd[3] = "-ExecutionPolicy";
        cmd[4] = "Bypass";
        System.arraycopy(psArgs, 0, cmd, 5, psArgs.length);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        p.getOutputStream().close();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (InputStream in = p.getInputStream()) {
                in.transferTo(out);
            } catch (Exception ignored) {
                // process ended
            }
        }, "Caster firewall output");
        reader.setDaemon(true);
        reader.start();
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new java.util.concurrent.TimeoutException("PowerShell did not finish");
        }
        reader.join(1000);
        if (p.exitValue() != 0) {
            throw new IllegalStateException("PowerShell exit " + p.exitValue());
        }
        return out.toString(StandardCharsets.UTF_8);
    }
}
