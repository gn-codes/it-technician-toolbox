package com.ittoolbox.services;

import java.util.regex.Pattern;

/** Validates host names and IP addresses typed by the user before they are passed to a command. */
public final class InputValidator {
    private static final Pattern HOSTNAME = Pattern.compile(
            "^(?=.{1,253}$)[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?"
                    + "(\\.[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?)*\\.?$");
    private static final Pattern IPV4_SHAPE = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9A-Fa-f:.]{2,45}$");

    private InputValidator() {
    }

    /** @return null when the input is acceptable, otherwise a message explaining the problem */
    public static String validateHost(String raw) {
        String host = raw == null ? "" : raw.trim();
        if (host.isEmpty()) {
            return "Please enter a host name or IP address, for example example.com or 8.8.8.8.";
        }
        if (host.contains("://") || host.contains("/") || host.contains("\\")) {
            return "Enter only a host name or IP address, without 'http://' or a path.";
        }
        if (host.matches(".*\\s.*")) {
            return "Host names and IP addresses cannot contain spaces.";
        }
        if (IPV4_SHAPE.matcher(host).matches()) {
            for (String part : host.split("\\.")) {
                if (Integer.parseInt(part) > 255) {
                    return "'" + host + "' is not a valid IPv4 address (each number must be 0-255).";
                }
            }
            return null;
        }
        if (host.contains(":")) {
            long colons = host.chars().filter(c -> c == ':').count();
            return IPV6.matcher(host).matches() && colons >= 2 ? null : "'" + host + "' is not a valid IPv6 address.";
        }
        if (!HOSTNAME.matcher(host).matches()) {
            return "'" + host + "' is not a valid host name. Use only letters, numbers, dots and hyphens.";
        }
        String withoutTrailingDot = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        String lastLabel = withoutTrailingDot.substring(withoutTrailingDot.lastIndexOf('.') + 1);
        if (lastLabel.matches("\\d+")) {
            // Windows would read this as an incomplete IP address, which is almost never what was meant.
            return "'" + host + "' looks like an incomplete IP address. Enter all four numbers (for example 192.168.1.1) or a name.";
        }
        return null;
    }

    public static boolean isIpLiteral(String host) {
        String h = host == null ? "" : host.trim();
        return IPV4_SHAPE.matcher(h).matches() || (h.contains(":") && IPV6.matcher(h).matches());
    }
}
