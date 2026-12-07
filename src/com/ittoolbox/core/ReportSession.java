package com.ittoolbox.core;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Collects every diagnostic result of the current session so it can be saved as one report. */
public final class ReportSession {
    private final List<ToolOutput> entries = new ArrayList<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    /** Adds a result. Invalid-input messages are not diagnostics, so they are ignored. */
    public void add(ToolOutput output) {
        if (output == null || output.status() == Status.INVALID_INPUT) {
            return;
        }
        synchronized (this) {
            entries.add(output);
        }
        fireChanged();
    }

    public void clear() {
        synchronized (this) {
            entries.clear();
        }
        fireChanged();
    }

    public synchronized int size() {
        return entries.size();
    }

    /** Listeners are called on whatever thread changed the session; UI code must switch to the UI thread. */
    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public String buildReport(String computerName) {
        List<ToolOutput> copy;
        synchronized (this) {
            copy = new ArrayList<>(entries);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("IT TECHNICIAN TOOLBOX - DIAGNOSTIC REPORT\n");
        sb.append("Generated : ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                .append('\n');
        sb.append("Computer  : ").append(computerName == null || computerName.isBlank() ? "Unknown" : computerName)
                .append('\n');
        sb.append("System    : ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.version")).append(" (").append(System.getProperty("os.arch"))
                .append(")\n");
        sb.append("Java      : ").append(System.getProperty("java.version")).append('\n');
        sb.append("Results   : ").append(copy.size()).append("\n\n");
        if (copy.isEmpty()) {
            sb.append("No diagnostics have been run yet. Use the other modules, then come back here to save the report.\n");
        }
        for (ToolOutput entry : copy) {
            sb.append(entry.toText()).append('\n');
        }
        sb.append("--- End of report ---\n");
        return sb.toString();
    }

    private void fireChanged() {
        for (Runnable listener : listeners) {
            try {
                listener.run();
            } catch (RuntimeException ignored) {
                // a faulty listener must never break diagnostics
            }
        }
    }
}
