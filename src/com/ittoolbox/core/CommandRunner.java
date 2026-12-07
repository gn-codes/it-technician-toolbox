package com.ittoolbox.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs external commands with ProcessBuilder. Commands are always passed as an argument list
 * (never through a shell string), so user input cannot be interpreted as extra commands.
 * Every failure mode (missing command, no permission, timeout, odd output) is turned into a
 * {@link CommandResult} instead of an exception.
 */
public final class CommandRunner {
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    private static final int MAX_OUTPUT_BYTES = 2 * 1024 * 1024;
    private static final Pattern PERMISSION_HINT =
            Pattern.compile("(?i)access is denied|requires elevation|as administrator|administrator privileges");
    private static volatile Charset consoleCharset;

    private CommandRunner() {
    }

    /** Runs a Windows-only command. On other systems it reports UNSUPPORTED instead of failing silently. */
    public static CommandResult runWindows(List<String> command, Duration timeout) {
        if (!PlatformInfo.isWindows()) {
            return new CommandResult(Status.UNSUPPORTED, -1, "", 0, display(command),
                    "This check uses the Windows command '" + first(command)
                            + "' and can only run on Windows 10/11.");
        }
        return run(command, timeout, consoleCharset());
    }

    /** Runs any command with the given time limit and output charset. Never throws. */
    public static CommandResult run(List<String> command, Duration timeout, Charset charset) {
        String display = display(command);
        if (command == null || command.isEmpty()) {
            return new CommandResult(Status.ERROR, -1, "", 0, display, "No command was given.");
        }
        long start = System.nanoTime();
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException e) {
            return startFailure(command, display, e, elapsedMillis(start));
        } catch (RuntimeException e) {
            return new CommandResult(Status.ERROR, -1, "", elapsedMillis(start), display,
                    "The command could not be started: " + e.getMessage());
        }

        closeQuietly(process.getOutputStream()); // some commands wait for input; give them none
        Capture capture = new Capture();
        Thread reader = new Thread(() -> capture.readAll(process.getInputStream()), "command-output-reader");
        reader.setDaemon(true);
        reader.start();

        try {
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                killTree(process);
                reader.join(1000);
                return new CommandResult(Status.TIMEOUT, -1, capture.text(charset), elapsedMillis(start), display,
                        "The command did not finish within " + timeout.toSeconds()
                                + " seconds and was stopped. Any output received so far is shown below.");
            }
            reader.join(3000);
        } catch (InterruptedException e) {
            killTree(process);
            Thread.currentThread().interrupt();
            return new CommandResult(Status.ERROR, -1, capture.text(charset), elapsedMillis(start), display,
                    "The command was interrupted.");
        }

        int exit = process.exitValue();
        String text = capture.text(charset);
        long millis = elapsedMillis(start);
        if (exit == 0) {
            return new CommandResult(Status.SUCCESS, 0, text, millis, display, "Command completed successfully.");
        }
        if (PERMISSION_HINT.matcher(text).find()) {
            return new CommandResult(Status.PERMISSION, exit, text, millis, display, elevationMessage());
        }
        return new CommandResult(Status.FAILED, exit, text, millis, display,
                "The command finished with exit code " + exit + ". See the output below.");
    }

    static String elevationMessage() {
        return "This check needs elevated (administrator) permissions. Close the app and start it again with "
                + "'Run as administrator', or run the same command yourself in an elevated terminal.";
    }

    private static CommandResult startFailure(List<String> command, String display, IOException e, long millis) {
        String msg = String.valueOf(e.getMessage());
        String lower = msg.toLowerCase();
        if (msg.contains("error=2") || lower.contains("no such file") || lower.contains("cannot find the file")) {
            return new CommandResult(Status.NOT_FOUND, -1, "", millis, display, "The command '" + first(command)
                    + "' was not found on this system. It may not be installed or may not be on the PATH.");
        }
        if (msg.contains("error=5") || msg.contains("error=13") || lower.contains("access is denied")
                || lower.contains("permission denied")) {
            return new CommandResult(Status.PERMISSION, -1, "", millis, display, elevationMessage());
        }
        return new CommandResult(Status.ERROR, -1, "", millis, display, "The command could not be started: " + msg);
    }

    private static void killTree(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private static void closeQuietly(OutputStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
            // nothing to do
        }
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static String display(List<String> command) {
        return command == null ? "" : String.join(" ", command);
    }

    private static String first(List<String> command) {
        return command == null || command.isEmpty() ? "" : command.get(0);
    }

    /**
     * Windows console programs write text in the console (OEM) code page, not UTF-8.
     * We ask 'chcp' once which one is active and fall back to the system default if that fails.
     */
    static Charset consoleCharset() {
        Charset cached = consoleCharset;
        if (cached != null) {
            return cached;
        }
        Charset detected = detectConsoleCharset();
        consoleCharset = detected;
        return detected;
    }

    private static Charset detectConsoleCharset() {
        try {
            CommandResult r = run(List.of("cmd.exe", "/c", "chcp"), Duration.ofSeconds(5), StandardCharsets.ISO_8859_1);
            Matcher m = Pattern.compile("(\\d{3,5})").matcher(r.output());
            if (r.isSuccess() && m.find()) {
                int codePage = Integer.parseInt(m.group(1));
                if (codePage == 65001) {
                    return StandardCharsets.UTF_8;
                }
                return Charset.forName("Cp" + codePage);
            }
        } catch (RuntimeException ignored) {
            // fall through to default
        }
        try {
            return Charset.forName(System.getProperty("native.encoding", Charset.defaultCharset().name()));
        } catch (RuntimeException e) {
            return Charset.defaultCharset();
        }
    }

    /** Collects process output on a helper thread, with a size cap so huge output cannot exhaust memory. */
    private static final class Capture {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private boolean truncated;

        void readAll(InputStream in) {
            byte[] chunk = new byte[8192];
            try {
                int n;
                while ((n = in.read(chunk)) != -1) {
                    synchronized (this) {
                        int room = MAX_OUTPUT_BYTES - buffer.size();
                        if (room > 0) {
                            buffer.write(chunk, 0, Math.min(n, room));
                        }
                        if (n > room) {
                            truncated = true;
                        }
                    }
                }
            } catch (IOException ignored) {
                // stream closed because the process ended or was killed
            }
        }

        synchronized String text(Charset charset) {
            String s = new String(buffer.toByteArray(), charset).replace("\r\n", "\n").replace('\r', '\n');
            s = s.replaceFirst("^\n+", "").stripTrailing();
            return truncated ? s + "\n\n[Output was too long and has been truncated.]" : s;
        }
    }
}
