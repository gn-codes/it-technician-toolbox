package com.ittoolbox.ui;

import com.ittoolbox.core.Status;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;

/** Shared look-and-feel helpers so every module looks the same. */
final class Ui {
    static final Color OK = new Color(0x1B7F3B);
    static final Color WARN = new Color(0xA85F00);
    static final Color BAD = new Color(0xB3261E);
    static final Color MUTED = new Color(0x555555);

    private static String monoFamily;

    private Ui() {
    }

    static Color colorFor(Status status) {
        return switch (status) {
            case SUCCESS -> OK;
            case WARNING -> WARN;
            default -> BAD;
        };
    }

    static Font mono(int size) {
        if (monoFamily == null) {
            String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            monoFamily = Arrays.asList(families).contains("Consolas") ? "Consolas" : Font.MONOSPACED;
        }
        return new Font(monoFamily, Font.PLAIN, size);
    }

    /** Title plus a short explanation (use &lt;br&gt; for a second line). */
    static JPanel header(String title, String description) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 22f));
        titleLabel.setAlignmentX(0f);
        JLabel descriptionLabel = new JLabel("<html>" + description + "</html>");
        descriptionLabel.setForeground(MUTED);
        descriptionLabel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        descriptionLabel.setAlignmentX(0f);
        panel.add(titleLabel);
        panel.add(descriptionLabel);
        return panel;
    }

    static JTextArea outputArea() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(mono(13));
        area.setMargin(new java.awt.Insets(8, 10, 8, 10));
        area.setTabSize(4);
        area.setLineWrap(true); // long messages wrap instead of needing sideways scrolling
        return area;
    }
}
