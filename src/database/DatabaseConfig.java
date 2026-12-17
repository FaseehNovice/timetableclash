package database;

import datastructures.HashMap;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DatabaseConfig {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/university_timetable"
                    + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private static final String FILE_NAME = "database.properties";

    private final String url;
    private final String user;
    private final String password;
    private final String source;

    private DatabaseConfig(String url, String user, String password, String source) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.source = source;
    }

    public static DatabaseConfig load() {
        Path file = findPropertiesFile();
        HashMap<String, String> properties = file == null ? new HashMap<>() : readProperties(file);

        String url = firstNonBlank(
                System.getenv("DB_URL"),
                properties.get("db.url"),
                DEFAULT_URL);
        String user = firstNonBlank(
                System.getenv("DB_USER"),
                properties.get("db.user"),
                "");
        String password = firstNonBlank(
                System.getenv("DB_PASSWORD"),
                properties.get("db.password"),
                "");
        return new DatabaseConfig(url, user, password,
                file == null ? "not found (using defaults)" : file.toAbsolutePath().toString());
    }

    private static HashMap<String, String> readProperties(Path file) {
        HashMap<String, String> properties = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                int equals = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!") || equals < 0) {
                    continue;
                }
                properties.put(line.substring(0, equals).trim(), line.substring(equals + 1).trim());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read " + file + ": " + ex.getMessage(), ex);
        }
        return properties;
    }

    private static Path findPropertiesFile() {
        String explicit = System.getProperty(FILE_NAME, System.getenv("DB_PROPERTIES"));
        if (explicit != null && !explicit.isBlank()) {
            Path path = Path.of(explicit.trim());
            return Files.isRegularFile(path) ? path : null;
        }
        Path fromWorkingDir = searchUpwards(Path.of("").toAbsolutePath());
        if (fromWorkingDir != null) {
            return fromWorkingDir;
        }
        try {
            Path classes = Path.of(DatabaseConfig.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            Path fromClasses = searchUpwards(classes);
            if (fromClasses != null) {
                return fromClasses;
            }
        } catch (Exception ignored) {
        }
        Path userPath = Path.of(System.getProperty("user.home"), ".comsats-timetable", FILE_NAME);
        return Files.isRegularFile(userPath) ? userPath : null;
    }

    private static Path searchUpwards(Path start) {
        for (Path dir = start; dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(FILE_NAME);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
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

    public String source() {
        return source;
    }
}
