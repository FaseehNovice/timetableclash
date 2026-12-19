package config;

// A configuration file is missing or wrong. The message says what to fix and
// never contains a secret value.
public final class ConfigurationException extends Exception {
    public ConfigurationException(String message) {
        super(message);
    }
}
