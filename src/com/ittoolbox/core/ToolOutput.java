package com.ittoolbox.core;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** One finished diagnostic: what was run, how it went, and its output. Also the unit stored in reports. */
public record ToolOutput(String title, String command, Status status, String message, String body, LocalDateTime time) {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String HEAVY = "=".repeat(70);
    private static final String LIGHT = "-".repeat(70);

    public ToolOutput {
        title = title == null ? "" : title;
        command = command == null ? "" : command;
        message = message == null ? "" : message;
        body = body == null ? "" : body;
        status = status == null ? Status.ERROR : status;
        time = time == null ? LocalDateTime.now() : time;
    }

    public static ToolOutput of(String title, String command, Status status, String message, String body) {
        return new ToolOutput(title, command, status, message, body, LocalDateTime.now());
    }

    public static ToolOutput fromCommand(String title, CommandResult result) {
        return of(title, result.commandLine(), result.status(), result.detail(), result.output());
    }

    public static ToolOutput invalid(String title, String message) {
        return of(title, "", Status.INVALID_INPUT, message, message);
    }

    public static ToolOutput error(String title, Throwable t) {
        return of(title, "", Status.ERROR, "An unexpected error occurred: " + t, "");
    }

    public ToolOutput withTitle(String newTitle) {
        return new ToolOutput(newTitle, command, status, message, body, time);
    }

    public ToolOutput withBody(String newBody) {
        return new ToolOutput(title, command, status, message, newBody, time);
    }

    public ToolOutput withResult(Status newStatus, String newMessage) {
        return new ToolOutput(title, command, newStatus, newMessage, body, time);
    }

    /** Readable text block used both on screen and in saved reports. */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(HEAVY).append('\n').append(title).append('\n').append(HEAVY).append('\n');
        sb.append("Time    : ").append(time.format(TIME_FORMAT)).append('\n');
        if (!command.isBlank()) {
            sb.append("Command : ").append(command).append('\n');
        }
        sb.append("Result  : ").append(status.label().toUpperCase());
        if (!message.isBlank()) {
            sb.append(" - ").append(message);
        }
        sb.append('\n').append(LIGHT).append('\n');
        sb.append(body.isBlank() ? "(no output)" : body).append('\n');
        return sb.toString();
    }
}
