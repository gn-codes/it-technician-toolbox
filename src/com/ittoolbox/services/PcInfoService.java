package com.ittoolbox.services;

import com.ittoolbox.core.CommandResult;
import com.ittoolbox.core.CommandRunner;
import com.ittoolbox.core.Status;
import com.ittoolbox.core.ToolOutput;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads basic computer information. Mostly uses Java APIs; only read-only Windows commands are used. */
public final class PcInfoService {
    public record DriveInfo(String root, String type, String label, long total, long free, String problem) {
        public double freePercent() {
            return total > 0 ? free * 100.0 / total : 0;
        }
    }

    public record MemoryInfo(long total, long free) {
        public long used() {
            return total - free;
        }

        public double usedPercent() {
            return total > 0 ? used() * 100.0 / total : 0;
        }
    }

    private interface SectionBody {
        void write(Report report) throws Exception;
    }

    private static volatile String cachedComputerName;

    private PcInfoService() {
    }

    public static String computerName() {
        String cached = cachedComputerName;
        if (cached != null) {
            return cached;
        }
        String name = System.getenv("COMPUTERNAME");
        if (name == null || name.isBlank()) {
            try {
                name = InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                name = "Unknown";
            }
        }
        cachedComputerName = name;
        return name;
    }

    /** @throws IllegalStateException when this Java runtime does not expose memory information */
    public static MemoryInfo memory() {
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            return new MemoryInfo(os.getTotalMemorySize(), os.getFreeMemorySize());
        }
        throw new IllegalStateException("Memory details are not available from this Java runtime.");
    }

    public static List<DriveInfo> drives() {
        List<DriveInfo> result = new ArrayList<>();
        File[] roots = File.listRoots();
        if (roots == null) {
            return result;
        }
        for (File root : roots) {
            try {
                FileStore store = Files.getFileStore(root.toPath());
                long total = store.getTotalSpace();
                if (total <= 0) {
                    result.add(new DriveInfo(root.toString(), store.type(), store.name(), 0, 0,
                            "No media or drive not ready"));
                } else {
                    result.add(new DriveInfo(root.toString(), store.type(), store.name(), total,
                            store.getUsableSpace(), null));
                }
            } catch (IOException | RuntimeException e) {
                result.add(new DriveInfo(root.toString(), "", "", 0, 0, "Not available (" + e.getMessage() + ")"));
            }
        }
        return result;
    }

    public static ToolOutput summary() {
        Report report = new Report();

        report.section("Computer", r -> r.line("Computer name", computerName()));

        report.section("Operating system", r -> {
            r.line("Name", System.getProperty("os.name"));
            r.line("Version", System.getProperty("os.version"));
            r.line("Architecture", System.getProperty("os.arch"));
            CommandResult ver = CommandRunner.runWindows(List.of("cmd.exe", "/c", "ver"), Duration.ofSeconds(10));
            if (ver.isSuccess() && !ver.output().isBlank()) {
                r.line("Windows version", ver.output().strip());
            }
        });

        report.section("Processor", r -> {
            String name = registryValue("HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0",
                    "ProcessorNameString");
            r.line("Processor", name != null ? name : "Not available");
            String id = System.getenv("PROCESSOR_IDENTIFIER");
            r.line("Identifier", id != null ? id : "Not available");
            r.line("Logical processors", String.valueOf(Runtime.getRuntime().availableProcessors()));
        });

        report.section("Memory (RAM)", r -> {
            MemoryInfo m = memory();
            r.line("Installed", Formats.bytes(m.total()));
            r.line("Available", Formats.bytes(m.free()));
            r.line("In use", Formats.bytes(m.used()) + String.format(Locale.ROOT, " (%.0f%%)", m.usedPercent()));
        });

        report.section("Storage", r -> {
            List<DriveInfo> drives = drives();
            if (drives.isEmpty()) {
                throw new IllegalStateException("No drives were found.");
            }
            for (DriveInfo d : drives) {
                if (d.problem() != null) {
                    r.line(d.root(), d.problem());
                    continue;
                }
                String text = String.format(Locale.ROOT, "%s total, %s free (%.0f%% free)", Formats.bytes(d.total()),
                        Formats.bytes(d.free()), d.freePercent());
                if (d.type() != null && !d.type().isBlank()) {
                    text += "  [" + d.type() + "]";
                }
                if (d.freePercent() < 10) {
                    text += "  ** LOW FREE SPACE **";
                }
                r.line(d.root(), text);
            }
        });

        if (report.problems == 0) {
            return ToolOutput.of("PC Information", "", Status.SUCCESS, "PC information collected.", report.text());
        }
        return ToolOutput.of("PC Information", "", Status.WARNING,
                "Some details could not be read. See the 'Not available' lines below.", report.text());
    }

    /** Full 'systeminfo' report (slow: can take 10-30 seconds). */
    public static ToolOutput detailedSystemInfo() {
        CommandResult r = CommandRunner.runWindows(List.of("systeminfo"), Duration.ofSeconds(90));
        return ToolOutput.fromCommand("Detailed System Information (systeminfo)", r);
    }

    /** Reads one value from the Windows registry with the read-only 'reg query' command. */
    private static String registryValue(String key, String value) {
        CommandResult r = CommandRunner.runWindows(List.of("reg", "query", key, "/v", value), Duration.ofSeconds(10));
        if (!r.isSuccess()) {
            return null;
        }
        Matcher m = Pattern.compile("(?m)^\\s*" + Pattern.quote(value) + "\\s+REG_\\w+\\s+(.+)$").matcher(r.output());
        return m.find() ? m.group(1).strip() : null;
    }

    /** Builds the text report section by section; a failing section never stops the others. */
    private static final class Report {
        private final StringBuilder sb = new StringBuilder();
        private int problems;

        void section(String title, SectionBody body) {
            sb.append(title).append('\n').append("-".repeat(title.length())).append('\n');
            try {
                body.write(this);
            } catch (Exception e) {
                problems++;
                sb.append("Not available: ").append(e.getMessage() == null ? e.toString() : e.getMessage()).append('\n');
            }
            sb.append('\n');
        }

        void line(String label, String value) {
            sb.append(String.format("%-20s %s%n", label + ":", value).replace(System.lineSeparator(), "\n"));
        }

        String text() {
            return sb.toString().stripTrailing();
        }
    }
}
