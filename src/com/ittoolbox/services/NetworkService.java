package com.ittoolbox.services;

import com.ittoolbox.core.CommandResult;
import com.ittoolbox.core.CommandRunner;
import com.ittoolbox.core.Status;
import com.ittoolbox.core.ToolOutput;

import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** IP configuration, ping, DNS lookup and a basic internet connectivity check. All read-only. */
public final class NetworkService {
    public static final int PING_COUNT = 4;
    static final String INTERNET_IP = "1.1.1.1";
    static final String INTERNET_NAME = "www.microsoft.com";

    /** A successful ping reply line contains "TTL=" (IPv4) or "time=/time<" (IPv4 and IPv6). */
    private static final Pattern REPLY_LINE = Pattern.compile("(?i)TTL=\\d+|[=<]\\d+\\s?ms");
    private static final Pattern AVERAGE = Pattern.compile("(?i)Average\\s*=\\s*(\\d+)\\s?ms");
    /** nslookup prints a "Name:" line only when it found an answer. */
    private static final Pattern ANSWER_LINE = Pattern.compile("(?im)^\\s*Name:\\s*\\S+");

    public record PingVerdict(Status status, String message) {
    }

    private final NetworkProbe probe;

    public NetworkService() {
        this(new SystemNetworkProbe());
    }

    public NetworkService(NetworkProbe probe) {
        this.probe = probe;
    }

    public ToolOutput ipConfiguration() {
        CommandResult r = CommandRunner.runWindows(List.of("ipconfig", "/all"), Duration.ofSeconds(20));
        return ToolOutput.fromCommand("IP Configuration (ipconfig /all)", r);
    }

    public ToolOutput ping(String rawHost) {
        String error = InputValidator.validateHost(rawHost);
        if (error != null) {
            return ToolOutput.invalid("Ping test", error);
        }
        String host = rawHost.trim();
        String title = "Ping test: " + host;
        CommandResult r = CommandRunner.runWindows(
                List.of("ping", "-n", String.valueOf(PING_COUNT), "-w", "2000", host), Duration.ofSeconds(30));
        ToolOutput base = ToolOutput.fromCommand(title, r);
        if (r.status() != Status.SUCCESS && r.status() != Status.FAILED) {
            return base; // command missing, unsupported, timed out, no permission...
        }
        PingVerdict verdict = interpretPing(r.output(), PING_COUNT);
        return base.withResult(verdict.status(), verdict.message());
    }

    /**
     * Judges ping output. The exit code alone is unreliable (Windows returns 0 even when the router answers
     * "destination unreachable"), so successful reply lines are counted instead.
     */
    public static PingVerdict interpretPing(String output, int requested) {
        String lower = output.toLowerCase(Locale.ROOT);
        if (lower.contains("could not find host")) {
            return new PingVerdict(Status.FAILED,
                    "The name could not be resolved to an IP address. Check the spelling and your DNS settings.");
        }
        int replies = 0;
        for (String line : output.split("\n")) {
            if (REPLY_LINE.matcher(line).find()) {
                replies++;
            }
        }
        replies = Math.min(replies, requested);
        if (replies >= requested) {
            Matcher avg = AVERAGE.matcher(output);
            String speed = avg.find() ? " Average response time: " + avg.group(1) + " ms." : "";
            return new PingVerdict(Status.SUCCESS,
                    "The host is reachable (" + replies + " of " + requested + " replies)." + speed);
        }
        if (replies > 0) {
            int loss = (requested - replies) * 100 / requested;
            return new PingVerdict(Status.WARNING, "Partial success: " + replies + " of " + requested
                    + " replies (" + loss + "% packet loss). The connection may be unstable.");
        }
        if (lower.contains("unreachable")) {
            return new PingVerdict(Status.FAILED,
                    "Destination unreachable: there is no route to that host. Check your router/gateway and connection.");
        }
        if (lower.contains("general failure")) {
            return new PingVerdict(Status.FAILED,
                    "General failure: the network adapter may be disconnected or disabled.");
        }
        if (lower.contains("timed out")) {
            return new PingVerdict(Status.FAILED,
                    "All requests timed out. The host may be offline, may block ping, or there is a network problem.");
        }
        return new PingVerdict(Status.FAILED, "No replies were received from the host.");
    }

    public ToolOutput dnsLookup(String rawHost) {
        String error = InputValidator.validateHost(rawHost);
        if (error != null) {
            return ToolOutput.invalid("DNS lookup", error);
        }
        String host = rawHost.trim();
        String title = "DNS lookup: " + host;
        boolean ipInput = InputValidator.isIpLiteral(host);

        CommandResult ns = CommandRunner.runWindows(List.of("nslookup", host), Duration.ofSeconds(20));
        boolean nsRan = ns.status() == Status.SUCCESS || ns.status() == Status.FAILED;
        boolean nsAnswer = nsRan && ANSWER_LINE.matcher(ns.output()).find();

        StringBuilder body = new StringBuilder("nslookup output:\n");
        body.append(ns.output().isBlank() ? "(no output)" : ns.output());
        if (!nsRan) {
            body.append("\nnslookup could not run: ").append(ns.detail());
        }

        List<String> addresses = List.of();
        if (!ipInput) {
            body.append("\n\nSystem resolver (Java):\n");
            try {
                addresses = probe.resolve(host);
                body.append(String.join("\n", addresses));
            } catch (UnknownHostException e) {
                body.append("The name could not be resolved.");
            } catch (RuntimeException e) {
                body.append("Lookup error: ").append(e.getMessage());
            }
        }

        ToolOutput out = ToolOutput.of(title, ns.commandLine(), Status.FAILED, "", body.toString());
        if (ipInput) {
            if (!nsRan) {
                return out.withResult(ns.status(), ns.detail());
            }
            return nsAnswer
                    ? out.withResult(Status.SUCCESS, "Reverse lookup found a host name for this IP address.")
                    : out.withResult(Status.WARNING,
                            "No host name (PTR record) was found for this IP address. This is common and not always a problem.");
        }
        boolean javaOk = !addresses.isEmpty();
        if (nsAnswer && javaOk) {
            return out.withResult(Status.SUCCESS, "Resolved " + host + " to " + addresses.get(0) + ".");
        }
        if (javaOk) {
            String why = nsRan
                    ? "nslookup did not report an answer (its output may not be recognised on non-English Windows)"
                    : "nslookup could not run (" + ns.detail() + ")";
            return out.withResult(Status.WARNING, why + ", but the system resolver found " + addresses.get(0) + ".");
        }
        if (nsAnswer) {
            return out.withResult(Status.WARNING, "nslookup found an answer but the system resolver did not. "
                    + "Check the hosts file, DNS cache, VPN or proxy settings.");
        }
        if (!nsRan) {
            return out.withResult(ns.status(), ns.detail() + " The system resolver could not resolve the name either.");
        }
        return out.withResult(Status.FAILED, "Could not resolve '" + host
                + "'. Check the spelling, your DNS server settings and your internet connection.");
    }

    /** Step-by-step connectivity test: local adapter, internet by IP, DNS, then a connection to a named site. */
    public ToolOutput connectivityCheck() {
        List<String> adapters = probe.activeIPv4Addresses();
        boolean adapterOk = !adapters.isEmpty();
        boolean ipOk = probe.canConnect(INTERNET_IP, 443, 3000);
        List<String> resolved = List.of();
        boolean dnsOk;
        try {
            resolved = probe.resolve(INTERNET_NAME);
            dnsOk = !resolved.isEmpty();
        } catch (UnknownHostException | RuntimeException e) {
            dnsOk = false;
        }
        boolean siteOk = dnsOk && probe.canConnect(INTERNET_NAME, 443, 4000);

        StringBuilder b = new StringBuilder();
        b.append(step(adapterOk, "Local network",
                adapterOk ? String.join("; ", adapters) : "No active adapter with a valid IPv4 address was found."));
        b.append(step(ipOk, "Internet by IP address", "TCP connection to " + INTERNET_IP + " port 443"));
        b.append(step(dnsOk, "DNS name resolution",
                dnsOk ? INTERNET_NAME + " -> " + resolved.get(0) : "Could not resolve " + INTERNET_NAME));
        b.append(step(siteOk, "Connection to a named site", dnsOk
                ? "TCP connection to " + INTERNET_NAME + " port 443" : "Skipped because DNS failed"));
        b.append("\nNo data is sent; the test only opens and closes a connection.");

        Status status;
        String message;
        if (siteOk) {
            status = Status.SUCCESS;
            message = "Internet connectivity is working."
                    + (ipOk ? "" : " (The test address " + INTERNET_IP + " was not reachable, which can be a firewall setting.)");
        } else if (!adapterOk) {
            status = Status.FAILED;
            message = "No active network connection was found. Check the cable, Wi-Fi and adapter status.";
        } else if (ipOk && !dnsOk) {
            status = Status.FAILED;
            message = "The internet is reachable by IP address, but DNS name resolution is failing. Check your DNS servers.";
        } else if (ipOk) {
            status = Status.WARNING;
            message = "Names resolve and the internet is reachable by IP, but the connection to " + INTERNET_NAME
                    + " failed. A firewall, proxy or that site may be the cause.";
        } else if (dnsOk) {
            status = Status.WARNING;
            message = "DNS works, but outgoing connections are failing. A firewall, VPN or proxy may be blocking them.";
        } else {
            status = Status.FAILED;
            message = "A network adapter is active, but there is no internet access. Check the router, gateway and ISP.";
        }
        return ToolOutput.of("Internet Connectivity Check", "", status, message, b.toString());
    }

    private static String step(boolean ok, String name, String detail) {
        return String.format("[%s] %-28s %s%n", ok ? "PASS" : "FAIL", name, detail).replace(System.lineSeparator(), "\n");
    }
}
