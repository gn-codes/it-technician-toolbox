package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;
import com.ittoolbox.services.DiagnosticCheck;
import com.ittoolbox.services.TroubleshootingService;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import java.awt.Component;
import java.awt.Dimension;

/** Pick a read-only check, read what it does, run it, and get guidance if it finds a problem. */
final class ChecksPanel extends ToolPanel {
    private final TroubleshootingService service = new TroubleshootingService();
    private final JComboBox<DiagnosticCheck> combo = new JComboBox<>();
    private final JLabel descriptionLabel = new JLabel();

    ChecksPanel(ReportSession session) {
        super("Troubleshooting Tools",
                "Safe, read-only checks for common network and system problems. Each check explains what it does<br>"
                        + "and suggests next steps if it finds a problem. Nothing is repaired or changed automatically.",
                session);
        for (DiagnosticCheck check : service.checks()) {
            combo.addItem(check);
        }
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
                                                          boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof DiagnosticCheck check) {
                    setText(check.name());
                }
                return this;
            }
        });
        combo.setPreferredSize(new Dimension(300, 30));
        combo.addActionListener(e -> updateDescription());

        addLabel(new JLabel("Check:  "));
        addAction(combo);
        addLabel(gap());
        addAction(button("Run Check", "Run the selected check", this::runSelected));

        newRow();
        descriptionLabel.setForeground(Ui.MUTED);
        addLabel(descriptionLabel);
        updateDescription();
    }

    private void updateDescription() {
        DiagnosticCheck check = (DiagnosticCheck) combo.getSelectedItem();
        if (check == null) {
            return;
        }
        descriptionLabel.setText("<html><body style='width:620px'><i>" + check.description() + "</i></body></html>");
    }

    private void runSelected() {
        DiagnosticCheck check = (DiagnosticCheck) combo.getSelectedItem();
        if (check != null) {
            run("Running: " + check.name() + "...", () -> service.run(check));
        }
    }

}
