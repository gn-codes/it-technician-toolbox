package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;
import com.ittoolbox.services.NetworkService;

import javax.swing.JLabel;
import javax.swing.JTextField;
import java.awt.Dimension;

/** Module 2: Network Diagnostics. */
final class NetworkPanel extends ToolPanel {
    private final NetworkService service = new NetworkService();
    private final JTextField hostField = new JTextField("example.com", 24);

    NetworkPanel(ReportSession session) {
        super("Network Diagnostics",
                "Check your IP settings, test a connection with ping, look up a DNS name, or test the internet.<br>"
                        + "These tests only read information. Network settings are never changed.",
                session);

        addAction(button("Show IP Configuration", "Runs 'ipconfig /all'",
                () -> run("Reading IP configuration...", service::ipConfiguration)));
        addLabel(gap());
        addAction(button("Check Internet Connectivity", "Tests adapter, internet access and DNS step by step",
                () -> run("Checking connectivity...", service::connectivityCheck)));

        newRow();
        addLabel(new JLabel("Host name or IP address:  "));
        hostField.setToolTipText("For example example.com or 8.8.8.8");
        hostField.setPreferredSize(new Dimension(260, 30));
        hostField.addActionListener(e -> pingAction());
        addAction(hostField);
        addLabel(gap());
        addAction(button("Ping", "Sends 4 ping requests to the host", this::pingAction));
        addLabel(gap());
        addAction(button("DNS Lookup", "Looks up the IP address of a name (or the name of an IP)", this::dnsAction));
    }

    private void pingAction() {
        String host = hostField.getText();
        run("Pinging " + host.trim() + "...", () -> service.ping(host));
    }

    private void dnsAction() {
        String host = hostField.getText();
        run("Looking up " + host.trim() + "...", () -> service.dnsLookup(host));
    }

}
