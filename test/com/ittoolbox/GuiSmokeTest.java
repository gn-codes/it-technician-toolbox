package com.ittoolbox;

import com.ittoolbox.ui.MainWindow;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Drives the real window under a virtual display: clicks buttons, waits for results, takes screenshots. */
public final class GuiSmokeTest {
    private static MainWindow window;
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        System.setProperty("toolbox.assumeWindows", "true");
        File shots = new File(args.length > 0 ? args[0] : System.getProperty("java.io.tmpdir") + File.separator + "toolbox-shots");
        shots.mkdirs();
        edt(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // default look
            }
            window = new MainWindow();
            window.setVisible(true);
            window.loadInitialData();
            return null;
        });

        // --- PC Information (page 0): summary loads automatically at start-up
        check("startup summary appears automatically", waitForText("Computer name:", 30));
        check("startup summary has memory + storage", text().contains("Memory (RAM)") && text().contains("Storage"));
        shot(shots, "01_pc_info");

        JButton detailed = button("Detailed System Info");
        click(detailed);
        check("button is disabled while a task runs", !enabled(detailed));
        check("other buttons disabled too (no double-start)", !enabled(button("Refresh PC Summary")));
        check("detailed info finishes", waitForText("TESTPC", 30));
        check("buttons re-enabled afterwards", waitEnabled(detailed, 10));
        shot(shots, "02_systeminfo");

        // --- Network (page 1)
        window.showPage(1);
        Thread.sleep(300);
        JTextField host = field();
        setText(host, "example.com");
        click(button("Ping"));
        check("ping shows result", waitForText("SUCCESS - The host is reachable", 20));
        shot(shots, "03_ping_ok");

        setText(host, "lossy.test");
        click(button("Ping"));
        check("lossy ping shows WARNING", waitForText("WARNING - Partial success", 20));

        setText(host, "bad host!");
        click(button("Ping"));
        check("invalid input shows clear message and does not run", waitForText("INVALID INPUT", 10) && !text().contains("Reply from"));
        shot(shots, "04_invalid_input");

        setText(host, "http://example.com");
        click(button("DNS Lookup"));
        check("URL typed in host box is rejected clearly", waitForText("without 'http://'", 10));

        setText(host, "localhost");
        click(button("DNS Lookup"));
        check("dns lookup result shown", waitForText("DNS lookup: localhost", 20));

        click(button("Show IP Configuration"));
        check("ipconfig output shown", waitForText("192.168.1.20", 20));
        click(button("Check Internet Connectivity"));
        check("connectivity check shows steps", waitForText("Internet Connectivity Check", 30) && text().contains("[PASS]") | text().contains("[FAIL]"));
        shot(shots, "05_connectivity");

        // --- Troubleshooting (page 2)
        window.showPage(2);
        Thread.sleep(300);
        JComboBox<?> combo = find(window, JComboBox.class).get(0);
        check("combo lists 10 checks", combo.getItemCount() == 10);
        for (int i = 0; i < combo.getItemCount(); i++) {
            final int index = i;
            edt(() -> {
                combo.setSelectedIndex(index);
                return null;
            });
            click(button("Run Check"));
            check("check #" + (i + 1) + " finishes and re-enables the button", waitEnabled(button("Run Check"), 30));
        }
        edt(() -> {
            combo.setSelectedIndex(4); // firewall -> permission message
            return null;
        });
        click(button("Run Check"));
        check("firewall check explains elevation", waitForText("PERMISSION NEEDED", 20) && text().toLowerCase().contains("administrator"));
        shot(shots, "06_troubleshooting_permission");
        edt(() -> {
            combo.setSelectedIndex(7); // disk
            return null;
        });
        click(button("Run Check"));
        check("disk check shows guidance when low", waitForText("Disk space", 20));
        shot(shots, "07_troubleshooting_disk");

        JTabbedPane tabs = find(window, JTabbedPane.class).get(0);
        edt(() -> {
            tabs.setSelectedIndex(1);
            return null;
        });
        Thread.sleep(300);
        shot(shots, "08_guidance");

        // --- Reports (page 3)
        window.showPage(3);
        Thread.sleep(500);
        String report = largestTextArea();
        check("report lists everything that was run", report.contains("DIAGNOSTIC REPORT") && report.contains("Ping test: example.com")
                && report.contains("PC Information") && report.contains("Key network services"));
        check("report excludes invalid input", !report.contains("INVALID INPUT"));
        shot(shots, "09_report");

        System.out.println("\nGUI checks passed: " + passed + "   failed: " + failed);
        edt(() -> {
            window.dispose();
            return null;
        });
        System.exit(failed == 0 ? 0 : 1);
    }

    // ---------- helpers ----------
    static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.println((ok ? "  ok   " : "  FAIL ") + name);
    }

    static <T> T edt(Callable<T> task) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(task.call());
            } catch (Exception e) {
                error.set(e);
            }
        });
        if (error.get() != null) {
            throw error.get();
        }
        return result.get();
    }

    static <T extends Component> List<T> find(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                found.add(type.cast(c));
            }
            if (c instanceof Container child) {
                found.addAll(find(child, type));
            }
        }
        return found;
    }

    /** Finds a button by its text among components that are actually showing. */
    static JButton button(String label) throws Exception {
        return edt(() -> find(window, JButton.class).stream()
                .filter(b -> label.equals(b.getText()) && b.isShowing()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Button not visible: " + label)));
    }

    static JTextField field() throws Exception {
        return edt(() -> find(window, JTextField.class).stream().filter(Component::isShowing).findFirst().orElseThrow());
    }

    static void setText(JTextField f, String value) throws Exception {
        edt(() -> {
            f.setText(value);
            return null;
        });
    }

    static void click(JButton b) throws Exception {
        edt(() -> {
            b.doClick();
            return null;
        });
    }

    static boolean enabled(JButton b) throws Exception {
        return edt(b::isEnabled);
    }

    static boolean waitEnabled(JButton b, int seconds) throws Exception {
        for (int i = 0; i < seconds * 20; i++) {
            if (enabled(b)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    /** Text of the output area that is currently showing. */
    static String text() throws Exception {
        return edt(() -> find(window, JTextArea.class).stream().filter(Component::isShowing)
                .map(JTextArea::getText).reduce("", (a, b) -> a.length() >= b.length() ? a : b));
    }

    static String largestTextArea() throws Exception {
        return text();
    }

    static boolean waitForText(String part, int seconds) throws Exception {
        for (int i = 0; i < seconds * 20; i++) {
            if (text().contains(part)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    static void shot(File dir, String name) throws Exception {
        Thread.sleep(250);
        edt(() -> {
            var root = window.getRootPane();
            BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            root.paint(g);
            g.dispose();
            ImageIO.write(image, "png", new File(dir, name + ".png"));
            return null;
        });
    }
}
