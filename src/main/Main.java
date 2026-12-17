package main;

import data.DatabaseRepository;
import data.TimetableRepository;
import database.DatabaseConfig;
import database.DatabaseConnection;
import ui.MainFrame;
import ui.Theme;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public final class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                start();
            }
        });
    }

    private static void start() {
        Theme.apply();
        TimetableRepository repository;
        try {
            DatabaseConfig config = DatabaseConfig.load();
            repository = new DatabaseRepository(new DatabaseConnection(config));
        } catch (IllegalStateException ex) {
            fail(ex.getMessage());
            return;
        }
        new MainFrame(repository).showMaximized();
    }

    private static void fail(String message) {
        System.err.println(message);
        JOptionPane.showMessageDialog(null, message, "Database Error", JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }
}
