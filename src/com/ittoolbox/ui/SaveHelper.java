package com.ittoolbox.ui;

import com.ittoolbox.core.ReportWriter;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Shows the "Save as" dialog and writes text files, reporting problems in plain language. */
final class SaveHelper {
    private SaveHelper() {
    }

    static void saveText(Component parent, String suggestedName, String content) {
        File start = new File(System.getProperty("user.home", "."));
        File documents = new File(start, "Documents");
        if (documents.isDirectory()) {
            start = documents;
        }
        JFileChooser chooser = new JFileChooser(start);
        chooser.setDialogTitle("Save as text file");
        chooser.setFileFilter(new FileNameExtensionFilter("Text file (*.txt)", "txt"));
        chooser.setSelectedFile(new File(start, suggestedName));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target;
        try {
            target = ReportWriter.withTxtExtension(chooser.getSelectedFile().toPath());
        } catch (InvalidPathException e) {
            JOptionPane.showMessageDialog(parent, "That file name is not valid:\n" + e.getMessage(),
                    "Cannot save", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (Files.exists(target) && JOptionPane.showConfirmDialog(parent,
                target.getFileName() + " already exists.\nDo you want to replace it?", "Replace file?",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            Path saved = ReportWriter.save(target, content);
            JOptionPane.showMessageDialog(parent, "Saved to:\n" + saved, "Saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(parent, "The file could not be saved.\n\n" + e.getMessage(),
                    "Cannot save", JOptionPane.ERROR_MESSAGE);
        }
    }
}
