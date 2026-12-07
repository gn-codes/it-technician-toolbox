package com.ittoolbox.services;

import java.util.Locale;

/** Small text-formatting helpers. */
final class Formats {
    private Formats() {
    }

    /** Formats a byte count the way Windows shows sizes (1 GB = 1024 MB). */
    static String bytes(long bytes) {
        if (bytes < 0) {
            return "n/a";
        }
        String[] units = {"B", "KB", "MB", "GB", "TB", "PB"};
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return unit == 0 ? bytes + " B" : String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }
}
