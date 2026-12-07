package com.ittoolbox.services;

import java.net.UnknownHostException;
import java.util.List;

/** Network operations used by the connectivity check, separated so they can be replaced in tests. */
public interface NetworkProbe {
    /** Resolves a name to IP address strings using the system resolver. */
    List<String> resolve(String host) throws UnknownHostException;

    /** Tries a plain TCP connection (no data is sent). */
    boolean canConnect(String host, int port, int timeoutMillis);

    /** Active adapters that have a usable IPv4 address, as "adapter name - address". */
    List<String> activeIPv4Addresses();
}
