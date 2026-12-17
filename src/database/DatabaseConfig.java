package database;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DatabaseConfig {
    private static final String URL =
            "jdbc:mysql://localhost:3306/university_timetable"
                    + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private static final String FILE_NAME = "database.properties";

    private final String user;
    private final String password;

    private DatabaseConfig(String user, String password) {
        this.user = user;
        this.password = password;
    }

    public static DatabaseConfig load() {
        try (BufferedReader reader = Files.newBufferedReader(Path.of(FILE_NAME))) {
            String user = valueOf(reader.readLine());
            String password = valueOf(reader.readLine());
            return new DatabaseConfig(user, password);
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

    public String url() {
        return URL;
    }

    public String user() {
        return user;
    }

    public String password() {
        return password;
    }
}
