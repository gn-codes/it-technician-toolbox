package com.ittoolbox;

import com.ittoolbox.core.CommandResult;
import com.ittoolbox.core.CommandRunner;
import com.ittoolbox.core.ReportSession;
import com.ittoolbox.core.ReportWriter;
import com.ittoolbox.core.Status;
import com.ittoolbox.core.ToolOutput;
import com.ittoolbox.services.DiagnosticCheck;
import com.ittoolbox.services.InputValidator;
import com.ittoolbox.services.NetworkProbe;
import com.ittoolbox.services.NetworkService;
import com.ittoolbox.services.PcInfoService;
import com.ittoolbox.services.TroubleshootingService;

import java.net.ServerSocket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Plain-Java test runner (no framework needed). Run with test/run-tests.sh.
 * On non-Windows systems it simulates Windows by putting mock commands (test/mockbin) on the PATH.
 */
public final class TestRunner {
    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        validatorTests();
        commandRunnerTests();
        pingInterpretationTests();
        networkServiceTests();
        connectivityTests();
        pcInfoTests();
        troubleshootingTests();
        reportTests();
        System.out.println();
        System.out.println("PASSED: " + passed + "   FAILED: " + failures.size());
        failures.forEach(f -> System.out.println("  FAIL: " + f));
        System.exit(failures.isEmpty() ? 0 : 1);
    }

    // ---------- helpers ----------
    static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }

    static void section(String title) {
        System.out.println("\n== " + title);
    }

    static void asWindows(boolean value) {
        System.setProperty("toolbox.assumeWindows", String.valueOf(value));
    }

    // ---------- input validation ----------
    static void validatorTests() {
        section("Input validation");
        for (String ok : new String[]{"example.com", "8.8.8.8", "localhost", "my-server.local", "::1", "2001:db8::1", " example.com "}) {
            check("accepts '" + ok + "'", InputValidator.validateHost(ok) == null);
        }
        for (String bad : new String[]{"", "   ", null, "999.1.1.1", "http://example.com", "example.com/path", "a b",
                "-evil", "exa mple.com", "host&calc", "host;dir", "a..b", "ex$ample.com", "123", "1.2.3.", "10.0.0", "x".repeat(300), "1.2.3"}) {
            String label = bad == null ? "null" : bad.length() > 20 ? bad.substring(0, 10) + "...(" + bad.length() + ")" : "'" + bad + "'";
            check("rejects " + label, InputValidator.validateHost(bad) != null);
        }
    }

    // ---------- command runner ----------
    static void commandRunnerTests() {
        section("CommandRunner (generic process handling)");
        var utf8 = StandardCharsets.UTF_8;
        CommandResult ok = CommandRunner.run(List.of("sh", "-c", "printf 'line1\\r\\nline2\\r\\n'"), Duration.ofSeconds(5), utf8);
        check("success status", ok.status() == Status.SUCCESS && ok.exitCode() == 0);
        check("CRLF normalised", ok.output().equals("line1\nline2"));

        CommandResult failed = CommandRunner.run(List.of("sh", "-c", "echo oops; exit 3"), Duration.ofSeconds(5), utf8);
        check("non-zero exit = FAILED with exit code", failed.status() == Status.FAILED && failed.exitCode() == 3);
        check("failed output captured", failed.output().contains("oops"));

        CommandResult err = CommandRunner.run(List.of("sh", "-c", "echo to-stderr 1>&2"), Duration.ofSeconds(5), utf8);
        check("stderr is captured", err.output().contains("to-stderr"));

        CommandResult missing = CommandRunner.run(List.of("definitely-not-a-real-command-xyz"), Duration.ofSeconds(5), utf8);
        check("missing command = NOT_FOUND (no crash)", missing.status() == Status.NOT_FOUND);
        check("NOT_FOUND message names the command", missing.detail().contains("definitely-not-a-real-command-xyz"));

        long t0 = System.nanoTime();
        CommandResult slow = CommandRunner.run(List.of("sh", "-c", "echo started; sleep 20"), Duration.ofMillis(700), utf8);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        check("hanging command = TIMEOUT", slow.status() == Status.TIMEOUT);
        check("timeout returns quickly (" + ms + " ms)", ms < 5000);
        check("partial output kept on timeout", slow.output().contains("started"));

        CommandResult denied = CommandRunner.run(List.of("sh", "-c", "echo 'Access is denied.'; exit 5"), Duration.ofSeconds(5), utf8);
        check("'Access is denied' = PERMISSION", denied.status() == Status.PERMISSION);
        check("PERMISSION explains elevation", denied.detail().toLowerCase().contains("administrator"));

        CommandResult big = CommandRunner.run(List.of("sh", "-c", "head -c 3000000 /dev/zero | tr '\\0' 'a'"), Duration.ofSeconds(10), utf8);
        check("huge output is truncated safely", big.output().length() < 2_200_000 && big.output().contains("truncated"));

        CommandResult none = CommandRunner.run(List.of(), Duration.ofSeconds(1), utf8);
        check("empty command = ERROR (no crash)", none.status() == Status.ERROR);

        CommandResult noInput = CommandRunner.run(List.of("sh", "-c", "cat; echo done"), Duration.ofSeconds(5), utf8);
        check("commands reading stdin do not hang", noInput.status() == Status.SUCCESS && noInput.output().contains("done"));

        asWindows(false);
        CommandResult unsupported = CommandRunner.runWindows(List.of("ipconfig", "/all"), Duration.ofSeconds(5));
        check("Windows command on non-Windows = UNSUPPORTED", unsupported.status() == Status.UNSUPPORTED);
        check("UNSUPPORTED explains why", unsupported.detail().contains("ipconfig") && unsupported.detail().contains("Windows"));
    }

    // ---------- ping parsing ----------
    static void pingInterpretationTests() {
        section("Ping output interpretation (sample Windows output)");
        String good = "Reply from 1.1.1.1: bytes=32 time=12ms TTL=57\nReply from 1.1.1.1: bytes=32 time=13ms TTL=57\n"
                + "Reply from 1.1.1.1: bytes=32 time=11ms TTL=57\nReply from 1.1.1.1: bytes=32 time=12ms TTL=57\n"
                + "Minimum = 11ms, Maximum = 13ms, Average = 12ms";
        var v = NetworkService.interpretPing(good, 4);
        check("all replies = SUCCESS", v.status() == Status.SUCCESS);
        check("average time reported", v.message().contains("12 ms"));
        check("<1ms replies count (time<1ms)",
                NetworkService.interpretPing("Reply from 127.0.0.1: bytes=32 time<1ms TTL=128\n".repeat(4), 4).status() == Status.SUCCESS);
        check("IPv6 replies (no TTL) count",
                NetworkService.interpretPing("Reply from ::1: time<1ms\n".repeat(4), 4).status() == Status.SUCCESS);
        var partial = NetworkService.interpretPing("Reply from 1.1.1.1: bytes=32 time=12ms TTL=57\nRequest timed out.\nRequest timed out.\nRequest timed out.", 4);
        check("some replies = WARNING with loss %", partial.status() == Status.WARNING && partial.message().contains("75%"));
        check("all timed out = FAILED", NetworkService.interpretPing("Request timed out.\n".repeat(4), 4).status() == Status.FAILED);
        var unreachable = NetworkService.interpretPing("Reply from 192.168.1.5: Destination host unreachable.\n".repeat(4), 4);
        check("'Destination unreachable' replies are NOT success", unreachable.status() == Status.FAILED && unreachable.message().contains("unreachable"));
        check("could not find host = FAILED (DNS)",
                NetworkService.interpretPing("Ping request could not find host x. Please check the name and try again.", 4).message().contains("resolved"));
        check("general failure = FAILED", NetworkService.interpretPing("PING: transmit failed. General failure.", 4).message().contains("General failure"));
        check("garbage output = FAILED (no crash)", NetworkService.interpretPing("???", 4).status() == Status.FAILED);
        check("empty output = FAILED (no crash)", NetworkService.interpretPing("", 4).status() == Status.FAILED);
    }

    // ---------- network service with mock Windows commands ----------
    static void networkServiceTests() {
        section("Network Diagnostics (mock Windows commands)");
        asWindows(true);
        NetworkService net = new NetworkService(new StubProbe(true, true, true, true));

        ToolOutput ip = net.ipConfiguration();
        check("ipconfig runs and output is shown", ip.status() == Status.SUCCESS && ip.body().contains("192.168.1.20"));

        ToolOutput pingOk = net.ping("example.com");
        check("ping success", pingOk.status() == Status.SUCCESS && pingOk.title().contains("example.com"));
        check("ping lossy = WARNING", net.ping("lossy.test").status() == Status.WARNING);
        check("ping down = FAILED", net.ping("down.test").status() == Status.FAILED);
        check("ping unreachable = FAILED", net.ping("unreachable.test").status() == Status.FAILED);
        check("ping unknown host = FAILED", net.ping("nohost.invalid").status() == Status.FAILED);
        ToolOutput invalid = net.ping("not a host!");
        check("ping invalid input rejected without running", invalid.status() == Status.INVALID_INPUT);
        check("ping empty input rejected", net.ping("").status() == Status.INVALID_INPUT);
        check("ping null input rejected", net.ping(null).status() == Status.INVALID_INPUT);
        check("ping injection attempt rejected", net.ping("example.com & calc").status() == Status.INVALID_INPUT);

        NetworkService realDns = new NetworkService(); // DNS tests need a resolver that really answers by name
        ToolOutput dnsOk = realDns.dnsLookup("localhost");
        check("dns lookup success", dnsOk.status() == Status.SUCCESS && dnsOk.message().contains("127.0.0.1"));
        ToolOutput dnsBad = realDns.dnsLookup("bad.invalid");
        check("dns lookup failure (bad name) reported", dnsBad.status() == Status.FAILED);
        check("dns reverse lookup of an IP works", realDns.dnsLookup("8.8.8.8").status() == Status.SUCCESS);
        check("dns invalid input rejected", net.dnsLookup("a b").status() == Status.INVALID_INPUT);

        asWindows(false);
        check("ipconfig on non-Windows = UNSUPPORTED", net.ipConfiguration().status() == Status.UNSUPPORTED);
        check("ping on non-Windows = UNSUPPORTED", net.ping("example.com").status() == Status.UNSUPPORTED);
        ToolOutput dnsFallback = net.dnsLookup("localhost");
        check("dns without nslookup falls back to system resolver (WARNING, explained)",
                dnsFallback.status() == Status.WARNING && dnsFallback.message().contains("nslookup could not run"));
        asWindows(true);
    }

    /** Controllable fake network. */
    record StubProbe(boolean adapter, boolean ip, boolean dns, boolean site) implements NetworkProbe {
        @Override
        public List<String> resolve(String host) throws UnknownHostException {
            if (!dns) {
                throw new UnknownHostException(host);
            }
            return List.of("203.0.113.7");
        }

        @Override
        public boolean canConnect(String host, int port, int timeoutMillis) {
            return host.equals(NetworkServiceHosts.IP) ? ip : site;
        }

        @Override
        public List<String> activeIPv4Addresses() {
            return adapter ? List.of("Ethernet - 192.168.1.20") : List.of();
        }
    }

    static final class NetworkServiceHosts {
        static final String IP = "1.1.1.1";
    }

    static void connectivityTests() throws Exception {
        section("Connectivity check logic (stubbed network)");
        check("everything works = SUCCESS", new NetworkService(new StubProbe(true, true, true, true)).connectivityCheck().status() == Status.SUCCESS);
        ToolOutput noAdapter = new NetworkService(new StubProbe(false, false, false, false)).connectivityCheck();
        check("no adapter = FAILED, says so", noAdapter.status() == Status.FAILED && noAdapter.message().contains("No active network"));
        ToolOutput dnsBroken = new NetworkService(new StubProbe(true, true, false, false)).connectivityCheck();
        check("IP ok but DNS broken = FAILED, mentions DNS", dnsBroken.status() == Status.FAILED && dnsBroken.message().contains("DNS"));
        check("no internet (adapter only) = FAILED", new NetworkService(new StubProbe(true, false, false, false)).connectivityCheck().status() == Status.FAILED);
        check("site blocked = WARNING", new NetworkService(new StubProbe(true, true, true, false)).connectivityCheck().status() == Status.WARNING);
        check("ICMP/IP blocked but site works = SUCCESS", new NetworkService(new StubProbe(true, false, true, true)).connectivityCheck().status() == Status.SUCCESS);
        check("report shows PASS/FAIL steps", dnsBroken.body().contains("[PASS]") && dnsBroken.body().contains("[FAIL]"));

        // real probe against a local server socket (works without internet)
        var probe = new com.ittoolbox.services.SystemNetworkProbe();
        try (ServerSocket server = new ServerSocket(0)) {
            check("real probe: connects to an open port", probe.canConnect("127.0.0.1", server.getLocalPort(), 1000));
        }
        check("real probe: closed port = false, no exception", !probe.canConnect("127.0.0.1", 1, 500));
        check("real probe: resolves localhost", probe.resolve("localhost").contains("127.0.0.1"));
        boolean threw = false;
        try {
            probe.resolve("name-that-does-not-exist.invalid");
        } catch (UnknownHostException e) {
            threw = true;
        }
        check("real probe: unknown name throws UnknownHostException", threw);
        check("real probe: adapter listing does not crash", probe.activeIPv4Addresses() != null);
        // the real service end to end (internet may be unavailable here; it must still return a clear verdict)
        ToolOutput real = new NetworkService().connectivityCheck();
        check("real connectivity check returns a verdict (" + real.status() + ")", real.status() != Status.ERROR && !real.message().isBlank());
    }

    // ---------- PC info ----------
    static void pcInfoTests() {
        section("PC Information");
        asWindows(true);
        ToolOutput s = PcInfoService.summary();
        check("summary succeeds", s.status() == Status.SUCCESS);
        for (String part : new String[]{"Computer name:", "Operating system", "Processor", "Memory (RAM)", "Storage", "Installed:", "Logical processors:"}) {
            check("summary contains '" + part + "'", s.body().contains(part));
        }
        check("Windows version string from 'ver'", s.body().contains("10.0.22631"));
        check("processor name from registry", s.body().contains("i5-1135G7"));
        check("memory values are real", PcInfoService.memory().total() > 0);
        check("at least one drive listed", !PcInfoService.drives().isEmpty());
        check("computer name not blank", !PcInfoService.computerName().isBlank());

        ToolOutput sys = PcInfoService.detailedSystemInfo();
        check("systeminfo runs", sys.status() == Status.SUCCESS && sys.body().contains("TESTPC"));
        asWindows(false);
        ToolOutput noReg = PcInfoService.summary();
        check("on non-Windows, summary still works and flags the gap (WARNING or SUCCESS, no crash)",
                noReg.status() == Status.SUCCESS || noReg.status() == Status.WARNING);
        check("systeminfo on non-Windows = UNSUPPORTED", PcInfoService.detailedSystemInfo().status() == Status.UNSUPPORTED);
        asWindows(true);
    }

    // ---------- troubleshooting ----------
    static void troubleshootingTests() {
        section("Troubleshooting Tools (mock Windows commands)");
        asWindows(true);
        TroubleshootingService service = new TroubleshootingService(new NetworkService(new StubProbe(true, true, true, true)));
        check("10 checks are defined", service.checks().size() == 10);
        for (DiagnosticCheck c : service.checks()) {
            check("check has name/description/guidance: " + c.id(), !c.name().isBlank() && !c.description().isBlank() && !c.guidance().isBlank());
        }
        for (DiagnosticCheck c : service.checks()) {
            ToolOutput out = service.run(c);
            boolean acceptable = switch (c.id()) {
                case "firewall" -> out.status() == Status.PERMISSION;
                case "disk" -> out.status() != Status.ERROR;
                default -> out.status() == Status.SUCCESS || out.status() == Status.WARNING;
            };
            check("runs '" + c.id() + "' -> " + out.status(), acceptable && !out.message().isBlank());
        }
        ToolOutput fw = service.run(byId(service, "firewall"));
        check("elevation needed is explained clearly", fw.message().toLowerCase().contains("administrator"));
        ToolOutput gw = service.run(byId(service, "gateway"));
        check("gateway check found 192.168.1.1 and pinged it", gw.title().contains("192.168.1.1") && gw.status() == Status.SUCCESS);
        ToolOutput procs = service.run(byId(service, "processes"));
        check("processes sorted by memory (chrome first)", procs.body().indexOf("chrome.exe") < procs.body().indexOf("explorer.exe") && procs.body().contains("793"));
        ToolOutput svc = service.run(byId(service, "services"));
        check("all services running = SUCCESS", svc.status() == Status.SUCCESS && svc.body().contains("DNS Client"));
        // real-world output: IPv6 gateway first, IPv4 on an indented continuation line
        String real = "   IPv4 Address. . . . . . . . . . . : 192.168.18.5(Preferred) \n"
                + "   Default Gateway . . . . . . . . . : fe80::1%11\n                                       192.168.18.1\n"
                + "   DHCP Server . . . . . . . . . . . : 192.168.18.1\n";
        check("gateway: IPv6 first, IPv4 on next line (real Windows 11 output)", "192.168.18.1".equals(TroubleshootingService.findIPv4Gateway(real)));
        check("gateway: single-line IPv4", "10.0.0.1".equals(TroubleshootingService.findIPv4Gateway("   Default Gateway . . . . . . . . . : 10.0.0.1\n")));
        check("gateway: empty gateway (disconnected adapter) = none", TroubleshootingService.findIPv4Gateway("   Default Gateway . . . . . . . . . : \n   DHCP Server . : 192.168.1.1\n") == null);
        check("gateway: IPv6 only = none", TroubleshootingService.findIPv4Gateway("   Default Gateway . . . . . . . . . : fe80::1%11\n   DHCP Server . : 1.2.3.4\n") == null);
        asWindows(false);
        ToolOutput unsupported = service.run(byId(service, "adapters"));
        check("check on non-Windows = UNSUPPORTED, explained", unsupported.status() == Status.UNSUPPORTED && unsupported.message().contains("Windows"));
        check("memory check works everywhere", service.run(byId(service, "memory")).status() != Status.ERROR);
        asWindows(true);
    }

    static DiagnosticCheck byId(TroubleshootingService s, String id) {
        return s.checks().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    // ---------- reports ----------
    static void reportTests() throws Exception {
        section("Diagnostic Reports");
        ReportSession session = new ReportSession();
        AtomicInteger notified = new AtomicInteger();
        session.addListener(notified::incrementAndGet);
        String empty = session.buildReport("PC1");
        check("empty report says nothing was run", empty.contains("No diagnostics have been run yet"));
        session.add(ToolOutput.of("Ping test: example.com", "ping -n 4 example.com", Status.SUCCESS, "Reachable", "Reply from x"));
        session.add(ToolOutput.of("IP Configuration", "ipconfig /all", Status.FAILED, "Bad", "oops \u00e9\u00fc \u4e2d"));
        session.add(ToolOutput.invalid("Ping test", "invalid"));
        session.add(null);
        check("invalid-input and null entries are not recorded", session.size() == 2);
        check("listeners are notified", notified.get() == 2);
        String report = session.buildReport("PC1");
        for (String part : new String[]{"DIAGNOSTIC REPORT", "Generated :", "Computer  : PC1", "Results   : 2", "Ping test: example.com",
                "Command : ping -n 4 example.com", "Result  : SUCCESS - Reachable", "Result  : FAILED - Bad", "Time    :", "End of report"}) {
            check("report contains '" + part + "'", report.contains(part));
        }

        Path dir = Files.createTempDirectory("toolbox-test");
        try {
            Path saved = ReportWriter.save(dir.resolve("my report"), report);
            check("'.txt' added automatically", saved.getFileName().toString().equals("my report.txt"));
            String back = Files.readString(saved, StandardCharsets.UTF_8);
            check("saved file content matches (UTF-8, unicode kept)", back.replace("\r\n", "\n").equals(report) && back.contains("\u4e2d"));
            Path again = ReportWriter.save(dir.resolve("my report.txt"), "second");
            check("saving again overwrites", again.equals(saved) && Files.readString(saved).trim().equals("second"));
            check("upper-case .TXT is kept", ReportWriter.save(dir.resolve("A.TXT"), "x").getFileName().toString().equals("A.TXT"));

            expectIo("saving into a missing folder gives a clear error", () -> ReportWriter.save(dir.resolve("nope/dir/file.txt"), "x"), "does not exist");
            Files.createDirectory(dir.resolve("afolder.txt"));
            expectIo("saving onto a folder gives a clear error", () -> ReportWriter.save(dir.resolve("afolder.txt"), "x"), "folder");
            expectIo("null path gives a clear error", () -> ReportWriter.save(null, "x"), "No file");
            Path ro = Files.createDirectory(dir.resolve("readonly"));
            if (ro.toFile().setWritable(false) && !Files.isWritable(ro)) {
                expectIo("read-only folder gives a clear error", () -> ReportWriter.save(ro.resolve("r.txt"), "x"), "ccess denied");
            } else {
                System.out.println("  skip read-only folder test (running as a user who ignores permissions)");
            }
            ro.toFile().setWritable(true);
        } finally {
            try (var walk = Files.walk(dir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        String name = ReportWriter.suggestedFileName("ITToolbox_Report", java.time.LocalDateTime.of(2026, 12, 6, 14, 3, 9));
        check("suggested file name has date and time", name.equals("ITToolbox_Report_20261206_140309.txt"));
        session.clear();
        check("clear empties the report", session.size() == 0 && notified.get() == 3);
    }

    interface IoAction {
        void run() throws Exception;
    }

    static void expectIo(String name, IoAction action, String messagePart) {
        try {
            action.run();
            check(name, false);
        } catch (java.io.IOException e) {
            check(name + " (\"" + e.getMessage() + "\")", e.getMessage().contains(messagePart));
        } catch (Exception e) {
            check(name + " (wrong exception " + e + ")", false);
        }
    }
}
