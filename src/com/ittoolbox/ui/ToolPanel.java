package com.ittoolbox.ui;

import com.ittoolbox.core.ReportSession;
import com.ittoolbox.core.ToolOutput;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Base class for a module screen: title, short explanation, action controls, a readable output area,
 * and a status bar. Actions run on a background thread so the window never freezes, and every result
 * is added to the session report.
 */
abstract class ToolPanel extends JPanel {
    private final ReportSession session;
    private final JTextArea output = Ui.outputArea();
    private final JLabel statusLabel = new JLabel("Ready.");
    private final JProgressBar progress = new JProgressBar();
    private final JPanel controlsHolder = new JPanel();
    private final List<JComponent> actions = new ArrayList<>();
    private JPanel currentRow;
    private ToolOutput lastOutput;
    private boolean busy;

    ToolPanel(String title, String description, ReportSession session) {
        this.session = session;
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 12, 22));

        controlsHolder.setLayout(new BoxLayout(controlsHolder, BoxLayout.Y_AXIS));
        controlsHolder.setAlignmentX(0f);
        JPanel header = Ui.header(title, description);
        header.setAlignmentX(0f);
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(header);
        top.add(Box.createVerticalStrut(12));
        top.add(controlsHolder);
        add(top, BorderLayout.NORTH);

        output.setText("Choose an action above to begin.");
        add(new JScrollPane(output), BorderLayout.CENTER);
        add(buildStatusBar(), BorderLayout.SOUTH);
    }

    /** Starts a new row of controls. */
    protected void newRow() {
        currentRow = null;
    }

    /** Adds a control to the current row; it is disabled while an action is running. */
    protected void addAction(JComponent component) {
        if (currentRow == null) {
            currentRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
            currentRow.setAlignmentX(0f);
            controlsHolder.add(currentRow);
        }
        currentRow.add(component);
        actions.add(component);
    }

    /** Adds a plain label to the current row. */
    protected void addLabel(JComponent label) {
        if (currentRow == null) {
            currentRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
            currentRow.setAlignmentX(0f);
            controlsHolder.add(currentRow);
        }
        currentRow.add(label);
    }

    /** Small horizontal space between controls in a row. */
    protected JLabel gap() {
        JLabel label = new JLabel();
        label.setPreferredSize(new Dimension(10, 1));
        return label;
    }

    protected JButton button(String text, String tooltip, Runnable onClick) {
        JButton button = new JButton(text);
        button.setToolTipText(tooltip);
        button.setMargin(new java.awt.Insets(6, 14, 6, 14));
        button.addActionListener(e -> onClick.run());
        return button;
    }

    /** Runs a diagnostic on a background thread and shows its result when finished. */
    protected void run(String busyMessage, Supplier<ToolOutput> task) {
        if (busy) {
            return;
        }
        setBusy(true, busyMessage);
        new SwingWorker<ToolOutput, Void>() {
            @Override
            protected ToolOutput doInBackground() {
                try {
                    return task.get();
                } catch (Throwable t) {
                    return ToolOutput.error("Unexpected error", t);
                }
            }

            @Override
            protected void done() {
                try {
                    showResult(get());
                } catch (Exception e) {
                    output.setText("An unexpected error occurred: " + e);
                    statusLabel.setForeground(Ui.BAD);
                    statusLabel.setText("Error: " + e);
                } finally {
                    setBusy(false, null);
                }
            }
        }.execute();
    }

    protected boolean isBusy() {
        return busy;
    }

    private void setBusy(boolean value, String message) {
        busy = value;
        for (JComponent action : actions) {
            action.setEnabled(!value);
        }
        progress.setVisible(value);
        if (value) {
            statusLabel.setForeground(Ui.MUTED);
            statusLabel.setText(message == null ? "Working..." : message);
        }
    }

    private void showResult(ToolOutput result) {
        lastOutput = result;
        output.setText(result.toText());
        output.setCaretPosition(0);
        session.add(result);
        String message = result.message();
        statusLabel.setForeground(Ui.colorFor(result.status()));
        statusLabel.setText(result.status().label() + ": " + (message.length() > 95 ? message.substring(0, 92) + "..." : message));
        statusLabel.setToolTipText(message);
    }

    private JPanel buildStatusBar() {
        progress.setIndeterminate(true);
        progress.setPreferredSize(new Dimension(110, 14));
        progress.setVisible(false);

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.add(progress);
        left.add(statusLabel);

        JButton copy = new JButton("Copy");
        copy.setToolTipText("Copy the output to the clipboard");
        copy.addActionListener(e -> copyOutput());
        JButton save = new JButton("Save This Output...");
        save.setToolTipText("Save only this output as a .txt file");
        save.addActionListener(e -> saveOutput());
        JButton clear = new JButton("Clear");
        clear.addActionListener(e -> {
            output.setText("");
            lastOutput = null;
            statusLabel.setForeground(Ui.MUTED);
            statusLabel.setText("Ready.");
        });
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.add(copy);
        right.add(save);
        right.add(clear);

        JPanel bar = new JPanel(new BorderLayout(10, 0));
        bar.add(left, BorderLayout.CENTER);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private void copyOutput() {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(output.getText()), null);
            statusLabel.setForeground(Ui.MUTED);
            statusLabel.setText("Output copied to the clipboard.");
        } catch (IllegalStateException | java.awt.HeadlessException e) {
            statusLabel.setForeground(Ui.BAD);
            statusLabel.setText("The clipboard is not available right now.");
        }
    }

    private void saveOutput() {
        if (lastOutput == null) {
            statusLabel.setForeground(Ui.WARN);
            statusLabel.setText("Nothing to save yet. Run an action first.");
            return;
        }
        String name = com.ittoolbox.core.ReportWriter.suggestedFileName("ITToolbox_Output",
                java.time.LocalDateTime.now());
        SaveHelper.saveText(this, name, lastOutput.toText());
    }
}
