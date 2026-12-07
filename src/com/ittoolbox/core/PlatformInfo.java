package com.ittoolbox.core;

import java.util.Locale;

/** Detects the operating system. The toolbox's command-based tools are designed for Windows 10/11. */
public final class PlatformInfo {
    private PlatformInfo() {
    }

    public static boolean isWindows() {
        // The override exists only so the automated tests can simulate Windows on another OS.
        String override = System.getProperty("toolbox.assumeWindows");
        if (override != null) {
            return Boolean.parseBoolean(override);
        }
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
