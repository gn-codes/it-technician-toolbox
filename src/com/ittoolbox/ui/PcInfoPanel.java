package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;
import com.ittoolbox.services.PcInfoService;

/** Module 1: PC Information. */
final class PcInfoPanel extends ToolPanel {
    PcInfoPanel(ReportSession session) {
        super("PC Information",
                "Shows the computer name, Windows version, processor, memory and storage.<br>"
                        + "Everything here is read-only. Nothing on your PC is changed.",
                session);
        addAction(button("Refresh PC Summary", "Read the basic computer details again", this::refreshSummary));
        addLabel(gap());
        addAction(button("Detailed System Info", "Runs the Windows 'systeminfo' command (can take up to a minute)",
                () -> run("Running systeminfo. This can take up to a minute...", PcInfoService::detailedSystemInfo)));
    }

    void refreshSummary() {
        run("Reading PC information...", PcInfoService::summary);
    }
}
