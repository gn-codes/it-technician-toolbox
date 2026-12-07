package com.ittoolbox.core;

/**
 * Result of running an external command.
 *
 * @param status      classified outcome
 * @param exitCode    process exit code, or -1 when the process did not finish normally
 * @param output      combined stdout/stderr text (newlines normalised to \n)
 * @param millis      run time in milliseconds
 * @param commandLine the command as a readable string
 * @param detail      short human-readable explanation of the outcome
 */
public record CommandResult(Status status, int exitCode, String output, long millis, String commandLine, String detail) {
    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }
}
