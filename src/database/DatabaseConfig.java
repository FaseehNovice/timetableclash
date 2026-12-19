package database;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DatabaseConfig {
    private static final String DATABASE = "university_timetable";
    private static final String URL_FORMAT =
            "jdbc:mysql://localhost:3306/%s"
                    + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private static final String FILE_NAME = "database.properties";

    private final String url;
    private final String user;
    private final String password;

    private DatabaseConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public static DatabaseConfig load() {
        try (BufferedReader reader = Files.newBufferedReader(Path.of(FILE_NAME))) {
            String user = valueOf(reader.readLine());
            String password = valueOf(reader.readLine());
            return new DatabaseConfig(String.format(URL_FORMAT, DATABASE), user, password);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read " + FILE_NAME + ": " + ex.getMessage());
        }
    }

    private static String valueOf(String line) {
        if (line == null) {
            return "";
        }
        return line.substring(line.indexOf('=') + 1).trim();
    }

    // The same login on another database on this server. Only the automated
    // tests use it, so they never touch the real timetable data.
    public DatabaseConfig forDatabase(String name) {
        if (!name.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid database name: " + name);
        }
        return new DatabaseConfig(String.format(URL_FORMAT, name), user, password);
    }

    public String url() {
        return url;
    }

    public String user() {
        return user;
    }

    public String password() {
        return password;
    }
}
