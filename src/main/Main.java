package main;

import data.DatabaseRepository;
import data.TimetableRepository;
import database.DatabaseConfig;
import database.DatabaseConnection;
import ui.MainFrame;
import ui.Theme;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Entry point. Always loads its data from the MySQL database configured through
 * database.properties or the DB_URL / DB_USER / DB_PASSWORD variables, and
 * stops with an explanation if the database cannot be reached.
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        SwingUtilities.invokeLater(() -> {
            Theme.apply();
            TimetableRepository repository;
            try {
                DatabaseConfig config = DatabaseConfig.load();
                DatabaseConnection connection = new DatabaseConnection(config);
                checkConnection(connection, config);
                repository = new DatabaseRepository(connection);
            } catch (IllegalStateException ex) {
                fail(ex.getMessage());
                return;
            }
            new MainFrame(repository).showMaximized();
        });
    }

    /** Opens one connection up front so a database problem is reported clearly. */
    private static void checkConnection(DatabaseConnection connection, DatabaseConfig config) {
        try (Connection ignored = connection.getConnection()) {
            // connected
        } catch (SQLException ex) {
            String reason = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (reason.contains("No suitable driver")) {
                throw new IllegalStateException("The MySQL driver was not found.\n"
                        + "Run the app with the lib folder on the classpath:\n"
                        + "    java -cp \"out;lib/*\" main.Main");
            }
            throw new IllegalStateException("Could not connect to the database:\n" + reason
                    + "\n\nURL: " + config.url()
                    + "\nUser: " + (config.user().isEmpty() ? "(none)" : config.user())
                    + "\nSettings file: " + config.source()
                    + "\n\nCheck that MySQL is running and that database.properties is correct.");
        }
    }

    private static void fail(String message) {
        System.err.println(message);
        JOptionPane.showMessageDialog(null, message, "Database Error", JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }
}
