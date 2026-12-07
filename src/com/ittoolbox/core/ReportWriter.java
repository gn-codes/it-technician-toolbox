package com.ittoolbox.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Saves report text to a local .txt file. */
public final class ReportWriter {
    private ReportWriter() {
    }

    public static String suggestedFileName(String prefix, LocalDateTime time) {
        return prefix + "_" + time.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".txt";
    }

    /** Adds ".txt" when the chosen name has no .txt extension. */
    public static Path withTxtExtension(Path target) {
        Path abs = target.toAbsolutePath();
        String name = abs.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(".txt") ? abs : abs.resolveSibling(name + ".txt");
    }

    /**
     * Writes the text as UTF-8 using the platform's line endings (so it reads well in Notepad).
     *
     * @return the file that was actually written
     * @throws IOException with a user-friendly message when the file cannot be saved
     */
    public static Path save(Path target, String content) throws IOException {
        if (target == null) {
            throw new IOException("No file was chosen.");
        }
        Path file = withTxtExtension(target);
        if (Files.isDirectory(file)) {
            throw new IOException("'" + file + "' is a folder, not a file.");
        }
        Path parent = file.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IOException("The folder does not exist: " + parent);
        }
        String text = (content == null ? "" : content).replace("\r\n", "\n").replace("\n", System.lineSeparator());
        try {
            Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (AccessDeniedException e) {
            throw new IOException("Access denied. You do not have permission to write to " + file
                    + ". Choose another folder such as Documents.", e);
        }
        return file;
    }
}
