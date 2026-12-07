package com.ittoolbox.services;

import com.ittoolbox.core.CommandResult;
import com.ittoolbox.core.CommandRunner;
import com.ittoolbox.core.Status;
import com.ittoolbox.core.ToolOutput;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Safe, read-only diagnostic checks. Nothing here changes settings, deletes files or repairs anything;
 * every check only reads information and then explains what the result may mean.
 */
public final class TroubleshootingService {
    private static final Pattern GATEWAY_LINE = Pattern.compile("(?i)^\\s*Default Gateway[ .]*:(.*)$");
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$");
    private static final Pattern SERVICE_STATE = Pattern.compile("(?im)STATE\\s*:\\s*\\d+\\s+(\\w+)");
    private static final Pattern CSV_FIELD = Pattern.compile("\"([^\"]*)\"");
    private static final String[][] NETWORK_SERVICES = {
            {"Dhcp", "DHCP Client"},
            {"Dnscache", "DNS Client"},
            {"NlaSvc", "Network Location Awareness"},
            {"LanmanWorkstation", "Workstation"}};

    private final NetworkService network;
    private final List<DiagnosticCheck> checks;

    public TroubleshootingService() {
        this(new NetworkService());
    }

    public TroubleshootingService(NetworkService network) {
        this.network = network;
        this.checks = List.copyOf(buildChecks());
    }

    public List<DiagnosticCheck> checks() {
        return checks;
    }

    /** Runs a check. Any unexpected error is reported as a result instead of being thrown. */
    public ToolOutput run(DiagnosticCheck check) {
        ToolOutput out;
        try {
            out = check.action().get();
        } catch (RuntimeException e) {
            return ToolOutput.error(check.name(), e);
        }
        boolean problem = out.status() == Status.FAILED || out.status() == Status.WARNING
                || out.status() == Status.TIMEOUT;
        if (problem) {
            String separator = out.body().isBlank() ? "" : "\n\n";
            out = out.withBody(out.body() + separator + "Suggested next steps:\n" + check.guidance());
        }
        return out;
    }

    private List<DiagnosticCheck> buildChecks() {
        List<DiagnosticCheck> list = new ArrayList<>();

        list.add(command("adapters", "Network adapter status",
                "Lists network adapters and whether each is connected or disconnected.", false,
                "- An adapter shown as 'Disconnected' has no link: check the cable, Wi-Fi switch or airplane mode.\n"
                        + "- 'Disabled' adapters can be enabled in Settings > Network & internet > Advanced network settings.\n"
                        + "- If your adapter is missing, check Device Manager for a driver problem.",
                Duration.ofSeconds(20), "netsh", "interface", "show", "interface"));

        list.add(new DiagnosticCheck("gateway", "Default gateway reachability",
                "Finds your router (default gateway) in the IP configuration and pings it.", false,
                "- If the gateway does not answer, the problem is between this PC and your router: Wi-Fi signal, cable or router.\n"
                        + "- Restart the router, then check again.\n"
                        + "- If there is no gateway at all, the PC did not receive network settings (DHCP). See 'Network adapter status'.",
                this::gatewayCheck));

        list.add(new DiagnosticCheck("services", "Key network services",
                "Checks that Windows services needed for networking (DHCP, DNS, Network Location, Workstation) are running.",
                false,
                "- A stopped service can cause 'no internet' or 'limited connectivity'.\n"
                        + "- Open Services (services.msc) and look at the stopped service. A restart or a reboot of the PC often resolves it.\n"
                        + "- This app only reads the status; it never starts or stops services.",
                this::servicesCheck));

        list.add(command("proxy", "Proxy configuration",
                "Shows the system-wide (WinHTTP) proxy setting.", false,
                "- An unexpected proxy can stop websites from loading.\n"
                        + "- Check Settings > Network & internet > Proxy and confirm the proxy is intended (for example on a work network).",
                Duration.ofSeconds(20), "netsh", "winhttp", "show", "proxy"));

        list.add(command("firewall", "Windows Firewall state",
                "Shows whether Windows Firewall is on for each network profile. May need administrator rights; the app tells you if permission is missing.", true,
                "- If the firewall is off and you did not turn it off, check your security software.\n"
                        + "- Change firewall settings in Windows Security > Firewall & network protection.",
                Duration.ofSeconds(20), "netsh", "advfirewall", "show", "allprofiles", "state"));

        list.add(command("connections", "Active network connections",
                "Lists current network connections and listening ports (netstat -an).", false,
                "- Look for unexpected remote addresses or ports you do not recognise.\n"
                        + "- A very long list of connections in 'SYN_SENT' state can point to a blocked or offline network.",
                Duration.ofSeconds(30), "netstat", "-an"));

        list.add(command("routes", "Routing table",
                "Shows how this PC decides where to send network traffic (route print).", false,
                "- A normal PC has an entry for 0.0.0.0 (the default route) pointing to your router.\n"
                        + "- If 0.0.0.0 is missing, the PC has no default gateway.",
                Duration.ofSeconds(20), "route", "print"));

        list.add(new DiagnosticCheck("disk", "Disk space",
                "Checks free space on every drive and warns when it is low.", false,
                "- Windows needs free space to run smoothly. Try to keep at least 15% free.\n"
                        + "- Use Settings > System > Storage to see what takes space and to run Storage Sense yourself.\n"
                        + "- Empty the Recycle Bin and uninstall programs you no longer use.",
                this::diskCheck));

        list.add(new DiagnosticCheck("memory", "Memory usage",
                "Checks how much RAM is in use.", false,
                "- Very high memory use makes a PC slow. Close programs you are not using.\n"
                        + "- Check 'Top memory-using processes' to find what is using the most memory.\n"
                        + "- If memory is always high, the PC may need more RAM.",
                this::memoryCheck));

        list.add(new DiagnosticCheck("processes", "Top memory-using processes",
                "Lists the 15 running processes that use the most memory.", false,
                "- Close or uninstall programs that use a lot of memory and that you do not need.\n"
                        + "- Use Task Manager (Ctrl+Shift+Esc) to look at startup programs.",
                this::processesCheck));

        return list;
    }

    private DiagnosticCheck command(String id, String name, String description, boolean elevation, String guidance,
                                    Duration timeout, String... command) {
        return new DiagnosticCheck(id, name, description, elevation, guidance,
                () -> ToolOutput.fromCommand(name, CommandRunner.runWindows(List.of(command), timeout)));
    }

    private ToolOutput gatewayCheck() {
        String name = "Default gateway reachability";
        CommandResult ip = CommandRunner.runWindows(List.of("ipconfig"), Duration.ofSeconds(20));
        if (!ip.isSuccess()) {
            return ToolOutput.fromCommand(name, ip);
        }
        String gateway = findIPv4Gateway(ip.output());
        if (gateway == null) {
            return ToolOutput.of(name, ip.commandLine(), Status.WARNING,
                    "No IPv4 default gateway was found in the IP configuration.", ip.output());
        }
        ToolOutput ping = network.ping(gateway);
        return ping.withTitle(name + " (" + gateway + ")");
    }

    /**
     * Finds the first IPv4 default gateway in 'ipconfig' output. A gateway entry can span several lines
     * (for example an IPv6 address first, then the IPv4 address on an indented continuation line).
     */
    public static String findIPv4Gateway(String ipconfigOutput) {
        boolean inGateway = false;
        for (String line : ipconfigOutput.split("\n")) {
            Matcher m = GATEWAY_LINE.matcher(line);
            String candidate;
            if (m.matches()) {
                inGateway = true;
                candidate = m.group(1).strip();
            } else if (inGateway && line.matches("^\\s{10,}\\S+\\s*$")) {
                candidate = line.strip(); // continuation line: just another address
            } else {
                inGateway = false;
                continue;
            }
            if (IPV4.matcher(candidate).matches()) {
                return candidate;
            }
        }
        return null;
    }

    private ToolOutput servicesCheck() {
        String name = "Key network services";
        StringBuilder body = new StringBuilder();
        List<String> notRunning = new ArrayList<>();
        for (String[] service : NETWORK_SERVICES) {
            CommandResult r = CommandRunner.runWindows(List.of("sc", "query", service[0]), Duration.ofSeconds(15));
            Status s = r.status();
            if (s == Status.UNSUPPORTED || s == Status.NOT_FOUND || s == Status.TIMEOUT || s == Status.ERROR
                    || s == Status.PERMISSION) {
                return ToolOutput.fromCommand(name, r);
            }
            Matcher m = SERVICE_STATE.matcher(r.output());
            String state = m.find() ? m.group(1).toUpperCase(Locale.ROOT) : "UNKNOWN";
            body.append(String.format("%-30s %s%n", service[1] + " (" + service[0] + ")", state)
                    .replace(System.lineSeparator(), "\n"));
            if (!"RUNNING".equals(state)) {
                notRunning.add(service[1] + " is " + state);
            }
        }
        if (notRunning.isEmpty()) {
            return ToolOutput.of(name, "sc query <service>", Status.SUCCESS,
                    "All key network services are running.", body.toString().stripTrailing());
        }
        return ToolOutput.of(name, "sc query <service>", Status.WARNING,
                String.join("; ", notRunning) + ".", body.toString().stripTrailing());
    }

    private ToolOutput diskCheck() {
        String name = "Disk space";
        List<PcInfoService.DriveInfo> drives = PcInfoService.drives();
        StringBuilder body = new StringBuilder();
        Status worst = Status.SUCCESS;
        String message = "All drives have healthy free space.";
        for (PcInfoService.DriveInfo d : drives) {
            if (d.problem() != null) {
                body.append(String.format("%-8s %s%n", d.root(), d.problem()));
                continue;
            }
            double free = d.freePercent();
            String flag = free < 5 ? "CRITICALLY LOW" : free < 15 ? "LOW" : "OK";
            body.append(String.format(Locale.ROOT, "%-8s %s free of %s (%.0f%%)  %s%n", d.root(),
                    Formats.bytes(d.free()), Formats.bytes(d.total()), free, flag));
            if (free < 5 && worst != Status.FAILED) {
                worst = Status.FAILED;
                message = "Drive " + d.root() + " is critically low on space (" + Math.round(free) + "% free).";
            } else if (free < 15 && worst == Status.SUCCESS) {
                worst = Status.WARNING;
                message = "Drive " + d.root() + " is running low on space (" + Math.round(free) + "% free).";
            }
        }
        if (drives.isEmpty()) {
            return ToolOutput.of(name, "", Status.ERROR, "No drives were found.", "");
        }
        return ToolOutput.of(name, "", worst, message, body.toString().replace(System.lineSeparator(), "\n").stripTrailing());
    }

    private ToolOutput memoryCheck() {
        String name = "Memory usage";
        PcInfoService.MemoryInfo m;
        try {
            m = PcInfoService.memory();
        } catch (IllegalStateException e) {
            return ToolOutput.of(name, "", Status.ERROR, e.getMessage(), "");
        }
        double used = m.usedPercent();
        String body = String.format(Locale.ROOT, "Installed : %s%nAvailable : %s%nIn use    : %s (%.0f%%)",
                Formats.bytes(m.total()), Formats.bytes(m.free()), Formats.bytes(m.used()), used)
                .replace(System.lineSeparator(), "\n");
        if (used >= 90) {
            return ToolOutput.of(name, "", Status.WARNING,
                    String.format(Locale.ROOT, "Memory use is very high (%.0f%%).", used), body);
        }
        return ToolOutput.of(name, "", Status.SUCCESS,
                String.format(Locale.ROOT, "Memory use is normal (%.0f%%).", used), body);
    }

    private ToolOutput processesCheck() {
        String name = "Top memory-using processes";
        CommandResult r = CommandRunner.runWindows(List.of("tasklist", "/fo", "csv", "/nh"), Duration.ofSeconds(30));
        ToolOutput base = ToolOutput.fromCommand(name, r);
        if (!r.isSuccess()) {
            return base;
        }
        record Proc(String name, String pid, long kb) {
        }
        List<Proc> processes = new ArrayList<>();
        for (String line : r.output().split("\n")) {
            Matcher m = CSV_FIELD.matcher(line);
            List<String> fields = new ArrayList<>();
            while (m.find()) {
                fields.add(m.group(1));
            }
            if (fields.size() >= 5) {
                String digits = fields.get(4).replaceAll("\\D", "");
                if (!digits.isEmpty()) {
                    processes.add(new Proc(fields.get(0), fields.get(1), Long.parseLong(digits)));
                }
            }
        }
        if (processes.isEmpty()) {
            return base.withResult(Status.WARNING, "The process list could not be read in the expected format.");
        }
        processes.sort(Comparator.comparingLong(Proc::kb).reversed());
        StringBuilder body = new StringBuilder(String.format("%-36s %8s  %12s%n", "Process", "PID", "Memory"));
        for (Proc p : processes.subList(0, Math.min(15, processes.size()))) {
            body.append(String.format("%-36s %8s  %12s%n", p.name(), p.pid(), Formats.bytes(p.kb() * 1024)));
        }
        return ToolOutput.of(name, r.commandLine(), Status.SUCCESS,
                "Showing the " + Math.min(15, processes.size()) + " processes using the most memory (of "
                        + processes.size() + " running).",
                body.toString().replace(System.lineSeparator(), "\n").stripTrailing());
    }
}
