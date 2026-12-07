package com.ittoolbox.services;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/** Real implementation of {@link NetworkProbe} using java.net. */
public final class SystemNetworkProbe implements NetworkProbe {
    @Override
    public List<String> resolve(String host) throws UnknownHostException {
        LinkedHashSet<String> addresses = new LinkedHashSet<>();
        for (InetAddress address : InetAddress.getAllByName(host)) {
            addresses.add(address.getHostAddress());
        }
        return new ArrayList<>(addresses);
    }

    @Override
    public boolean canConnect(String host, int port, int timeoutMillis) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public List<String> activeIPv4Addresses() {
        List<String> result = new ArrayList<>();
        try {
            var interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) {
                return result;
            }
            for (NetworkInterface ni : Collections.list(interfaces)) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InetAddress address : Collections.list(ni.getInetAddresses())) {
                    if (address instanceof Inet4Address && !address.isLinkLocalAddress()) {
                        result.add(ni.getDisplayName() + " - " + address.getHostAddress());
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // treated as "no adapters found"
        }
        return result;
    }
}
