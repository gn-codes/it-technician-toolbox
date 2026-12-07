package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;
import com.ittoolbox.core.ReportWriter;
import com.ittoolbox.services.PcInfoService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.time.LocalDateTime;

/** Module 4: Diagnostic Reports. Shows everything run so far and saves it as a .txt file. */
final class ReportsPanel extends JPanel {
    private final ReportSession session;
    private final JTextArea preview = Ui.outputArea();
    private final JLabel countLabel = new JLabel();
    private final JLabel noteLabel = new JLabel(" ");

    ReportsPanel(ReportSession session) {
        this.session = session;
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 12, 22));
        add(Ui.header("Diagnostic Reports",
                "Every result from the other modules is added to this report automatically.<br>"
                        + "Review it here, then save it as a readable text (.txt) file with the date and time."),
                BorderLayout.NORTH);
        add(new JScrollPane(preview), BorderLayout.CENTER);

        JButton save = new JButton("Save Report as TXT...");
        save.addActionListener(e -> SaveHelper.saveText(this,
                ReportWriter.suggestedFileName("ITToolbox_Report", LocalDateTime.now()), currentReport()));
        JButton copy = new JButton("Copy to Clipboard");
        copy.addActionListener(e -> copy());
        JButton clear = new JButton("Clear Report");
        clear.addActionListener(e -> clearReport());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        save.setMargin(new java.awt.Insets(6, 14, 6, 14));
        buttons.add(save);
        buttons.add(javax.swing.Box.createHorizontalStrut(8));
        buttons.add(copy);
        buttons.add(javax.swing.Box.createHorizontalStrut(8));
        buttons.add(clear);
        buttons.add(javax.swing.Box.createHorizontalStrut(16));
        buttons.add(countLabel);

        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(buttons, BorderLayout.NORTH);
        noteLabel.setForeground(Ui.MUTED);
        bottom.add(noteLabel, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        session.addListener(() -> SwingUtilities.invokeLater(this::refresh));
        refresh();
    }

    private String currentReport() {
        return session.buildReport(PcInfoService.computerName());
    }

    private void refresh() {
        preview.setText(currentReport());
        preview.setCaretPosition(0);
        int n = session.size();
        countLabel.setText(n + (n == 1 ? " result" : " results") + " in this report");
    }

    private void copy() {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(currentReport()), null);
            noteLabel.setForeground(Ui.MUTED);
            noteLabel.setText("Report copied to the clipboard.");
        } catch (IllegalStateException | java.awt.HeadlessException e) {
            noteLabel.setForeground(Ui.BAD);
            noteLabel.setText("The clipboard is not available right now.");
        }
    }

    private void clearReport() {
        if (session.size() == 0) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, "Remove all " + session.size() + " results from this report?",
                "Clear report", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            session.clear();
            noteLabel.setText(" ");
        }
    }
}
