package com.ittoolbox.core;

/** Outcome of a command or diagnostic check. */
public enum Status {
    SUCCESS("Success"),
    WARNING("Warning"),
    FAILED("Failed"),
    NOT_FOUND("Command not found"),
    TIMEOUT("Timed out"),
    PERMISSION("Permission needed"),
    UNSUPPORTED("Not supported"),
    INVALID_INPUT("Invalid input"),
    ERROR("Error");

    private final String label;

    Status(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
