package com.ittoolbox.ui;

import com.ittoolbox.services.GuidanceLibrary;

import javax.swing.BorderFactory;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Font;

/** Written troubleshooting guidance for common problems. Nothing here runs a command. */
final class GuidancePanel extends JPanel {
    GuidancePanel() {
        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 12, 22));
        add(Ui.header("Common Issues Guide",
                "Pick a problem to see a step-by-step approach using this toolbox.<br>"
                        + "These are written instructions only; the app does not run any of them."), BorderLayout.NORTH);

        JList<GuidanceLibrary.Topic> list = new JList<>(GuidanceLibrary.topics().toArray(new GuidanceLibrary.Topic[0]));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(34);
        list.setFont(list.getFont().deriveFont(Font.PLAIN, 14f));

        JTextArea text = new JTextArea();
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(text.getFont().deriveFont(Font.PLAIN, 14f));
        text.setMargin(new java.awt.Insets(12, 14, 12, 14));

        list.addListSelectionListener(e -> {
            GuidanceLibrary.Topic topic = list.getSelectedValue();
            if (!e.getValueIsAdjusting() && topic != null) {
                text.setText(topic.title().toUpperCase() + "\n\n" + topic.text());
                text.setCaretPosition(0);
            }
        });
        list.setSelectedIndex(0);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(list), new JScrollPane(text));
        split.setDividerLocation(280);
        split.setResizeWeight(0.0);
        add(split, BorderLayout.CENTER);
    }
}
