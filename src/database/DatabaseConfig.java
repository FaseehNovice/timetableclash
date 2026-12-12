package database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class DatabaseConfig {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/comsats_timetable"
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
        Properties properties = new Properties();
        Path file = findPropertiesFile();
        if (file != null) {
            try (InputStream input = Files.newInputStream(file)) {
                properties.load(input);
            } catch (IOException ex) {
                throw new IllegalStateException("Could not read " + file + ": " + ex.getMessage(), ex);
            }
        }

        String url = firstNonBlank(
                System.getenv("DB_URL"),
                properties.getProperty("db.url"),
                DEFAULT_URL);
        String user = firstNonBlank(
                System.getenv("DB_USER"),
                properties.getProperty("db.user"),
                "");
        String password = firstNonBlank(
                System.getenv("DB_PASSWORD"),
                properties.getProperty("db.password"),
                "");
        return new DatabaseConfig(url, user, password,
                file == null ? "not found (using defaults)" : file.toAbsolutePath().toString());
    }

    /**
     * Looks for database.properties: an explicit path (-Ddatabase.properties or
     * DB_PROPERTIES), then the working directory and its parents, then the
     * folders above the compiled classes (so running from out/ still finds the
     * project's file), then ~/.comsats-timetable.
     */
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
            // code location unavailable; fall through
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

    /** Where the settings came from, for error messages. */
    public String source() {
        return source;
    }
}
