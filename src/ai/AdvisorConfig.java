package ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

public final class AdvisorConfig {
    public static final String FILE_NAME = ".env";
    public static final String MODEL = "gemini-3.5-flash";

    private static final String API_KEY = "GEMINI_API_KEY";

    private final String apiKey;
    private final String problem;

    private AdvisorConfig(String apiKey, String problem) {
        this.apiKey = apiKey;
        this.problem = problem;
    }

    public static AdvisorConfig load() {
        return load(Path.of(FILE_NAME));
    }

    public static AdvisorConfig load(Path file) {
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException ex) {
            return notConfigured(FILE_NAME + " was not found in "
                    + file.toAbsolutePath().getParent() + ". Copy .env.example to .env and set "
                    + API_KEY + ".");
        } catch (IOException ex) {
            return notConfigured("Could not read " + FILE_NAME + ": "
                    + ex.getClass().getSimpleName() + ".");
        }
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        String key = null;
        for (String rawLine : text.split("\n")) {
            String line = rawLine.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String name = line.substring(0, equals).strip();
            if (name.startsWith("export ")) {
                name = name.substring(7).strip();
            }
            if (name.equals(API_KEY)) {
                key = unquote(line.substring(equals + 1).strip());
            }
        }
        if (key == null || key.isEmpty() || key.equals("...")) {
            return notConfigured(FILE_NAME + " does not set " + API_KEY
                    + ". Add a line " + API_KEY + "=... with a free Google AI Studio key.");
        }
        return new AdvisorConfig(key, null);
    }

    public boolean isConfigured() {
        return apiKey != null && problem == null;
    }

    public String problem() {
        return problem;
    }

    String apiKey() {
        return apiKey;
    }

    public String model() {
        return MODEL;
    }

    @Override
    public String toString() {
        return "AdvisorConfig[model=" + MODEL + ", configured=" + isConfigured() + "]";
    }

    private static AdvisorConfig notConfigured(String problem) {
        return new AdvisorConfig(null, problem);
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            if ((first == '"' || first == '\'') && value.charAt(value.length() - 1) == first) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
