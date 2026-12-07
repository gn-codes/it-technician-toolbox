package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;

import javax.swing.JTabbedPane;

/** Module 3: Troubleshooting Tools, with two tabs: safe diagnostic checks and a written guide. */
final class TroubleshootingPanel extends JTabbedPane {
    TroubleshootingPanel(ReportSession session) {
        addTab("Diagnostic Checks", new ChecksPanel(session));
        addTab("Common Issues Guide", new GuidancePanel());
    }
}
