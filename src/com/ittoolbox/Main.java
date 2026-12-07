package com.ittoolbox;

import com.ittoolbox.ui.MainWindow;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.GraphicsEnvironment;

/** Entry point of the IT Technician Toolbox. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("IT Technician Toolbox needs a graphical desktop and cannot run headless.");
            System.exit(1);
        }
        // Safety net: an unexpected error shows a message instead of silently killing a window.
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    "An unexpected error occurred, but the application is still running.\n\n" + error,
                    "Unexpected error", JOptionPane.ERROR_MESSAGE));
        });
        SwingUtilities.invokeLater(Main::showWindow);
    }

    private static void showWindow() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // the default Swing look is fine
        }
        MainWindow window = new MainWindow();
        window.setVisible(true);
        window.loadInitialData();
    }
}
