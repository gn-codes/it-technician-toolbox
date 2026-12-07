package com.ittoolbox.ui;

import com.ittoolbox.core.PlatformInfo;
import com.ittoolbox.core.ReportSession;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;

/** Main window: navigation sidebar on the left, the selected module on the right. */
public final class MainWindow extends JFrame {
    private static final String[] PAGES = {"PC Information", "Network Diagnostics", "Troubleshooting Tools",
            "Diagnostic Reports"};
    private static final Color NAVY = new Color(0x1E293B);
    private static final Color BLUE = new Color(0x2563EB);

    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JList<String> navigation = new JList<>(PAGES);
    private final PcInfoPanel pcInfoPanel;

    public MainWindow() {
        super("IT Technician Toolbox");
        ReportSession session = new ReportSession();
        pcInfoPanel = new PcInfoPanel(session);
        content.add(pcInfoPanel, PAGES[0]);
        content.add(new NetworkPanel(session), PAGES[1]);
        content.add(new TroubleshootingPanel(session), PAGES[2]);
        content.add(new ReportsPanel(session), PAGES[3]);

        setLayout(new BorderLayout());
        add(buildSidebar(), BorderLayout.WEST);
        add(content, BorderLayout.CENTER);
        setJMenuBar(buildMenuBar());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(900, 600));
        setSize(1100, 740);
        setLocationRelativeTo(null);
    }

    /** Called once after the window is visible: reads the basic PC summary so the first screen is not empty. */
    public void loadInitialData() {
        pcInfoPanel.refreshSummary();
    }

    public void showPage(int index) {
        navigation.setSelectedIndex(index);
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(NAVY);
        side.setPreferredSize(new Dimension(230, 0));

        JLabel title = new JLabel("<html>IT Technician<br>Toolbox</html>");
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 21f));
        title.setBorder(BorderFactory.createEmptyBorder(24, 20, 20, 10));
        side.add(title, BorderLayout.NORTH);

        navigation.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        navigation.setFixedCellHeight(46);
        navigation.setBackground(NAVY);
        navigation.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
                                                          boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, false);
                label.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 10));
                label.setFont(label.getFont().deriveFont(selected ? Font.BOLD : Font.PLAIN, 14f));
                label.setForeground(Color.WHITE);
                label.setBackground(selected ? BLUE : NAVY);
                return label;
            }
        });
        navigation.addListSelectionListener(e -> {
            int index = navigation.getSelectedIndex();
            if (!e.getValueIsAdjusting() && index >= 0) {
                cards.show(content, PAGES[index]);
            }
        });
        navigation.setSelectedIndex(0);
        side.add(navigation, BorderLayout.CENTER);

        String footerText = "Read-only diagnostics.<br>No system settings are changed.";
        if (!PlatformInfo.isWindows()) {
            footerText += "<br><br><font color='#FBBF24'>Not running on Windows: command-based tools will report "
                    + "'not supported'.</font>";
        }
        JLabel footer = new JLabel("<html>" + footerText + "</html>");
        footer.setForeground(new Color(0xCBD5E1));
        footer.setFont(footer.getFont().deriveFont(Font.PLAIN, 12f));
        footer.setBorder(BorderFactory.createEmptyBorder(10, 20, 20, 10));
        side.add(footer, BorderLayout.SOUTH);
        return side;
    }

    private JMenuBar buildMenuBar() {
        JMenu file = new JMenu("File");
        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(e -> dispose());
        file.add(exit);

        JMenu help = new JMenu("Help");
        JMenuItem about = new JMenuItem("About");
        about.addActionListener(e -> JOptionPane.showMessageDialog(this,
                "IT Technician Toolbox 1.0\n\n"
                        + "A read-only desktop utility for common IT support checks on Windows 10/11.\n"
                        + "It uses local diagnostics only. No external APIs and no database.\n\n"
                        + "Running on Java " + System.getProperty("java.version"),
                "About", JOptionPane.INFORMATION_MESSAGE));
        help.add(about);

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(help);
        return bar;
    }
}
