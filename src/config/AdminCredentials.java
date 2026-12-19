package config;

import datastructures.ArrayUtil;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.io.IOException;

// The administrator login, read from the .env file in the folder the portal
// is started from:
//     ADMIN_USERNAME=ADMIN
//     ADMIN_PASSWORD=change-me
// Values are kept as char arrays, never as Strings, and are wiped by close().
// Credentials are loaded for one login attempt and then wiped, so a changed
// .env applies to the next attempt and nothing outlives the check.
public final class AdminCredentials implements AutoCloseable {
    public static final String FILE_NAME = ".env";
    private static final String USERNAME_KEY = "ADMIN_USERNAME";
    private static final String PASSWORD_KEY = "ADMIN_PASSWORD";

    private char[] username;
    private char[] password;

    private AdminCredentials(char[] username, char[] password) {
        this.username = username;
        this.password = password;
    }

    public static AdminCredentials load() throws ConfigurationException {
        return load(Path.of(FILE_NAME));
    }

    public static AdminCredentials load(Path file) throws ConfigurationException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (NoSuchFileException ex) {
            throw new ConfigurationException("The administrator login is not configured: "
                    + FILE_NAME + " was not found in " + file.toAbsolutePath().getParent()
                    + ". Copy .env.example to .env and set " + USERNAME_KEY + " and "
                    + PASSWORD_KEY + ".");
        } catch (IOException ex) {
            throw new ConfigurationException("Could not read " + FILE_NAME + ": "
                    + ex.getClass().getSimpleName() + ".");
        }
        char[] user = null;
        char[] pass = null;
        try {
            int lineStart = 0;
            int lineNumber = 0;
            if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                    && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
                lineStart = 3;
            }
            while (lineStart <= bytes.length) {
                int lineEnd = lineStart;
                while (lineEnd < bytes.length && bytes[lineEnd] != '\n') {
                    lineEnd++;
                }
                lineNumber++;
                int start = skipSpaces(bytes, lineStart, lineEnd);
                int end = trimEnd(bytes, start, lineEnd);
                if (start < end && bytes[start] != '#') {
                    int equals = indexOf(bytes, start, end, (byte) '=');
                    if (equals < 0) {
                        throw new ConfigurationException(FILE_NAME + " line " + lineNumber
                                + " is not in the form KEY=VALUE.");
                    }
                    String key = new String(bytes, start, trimEnd(bytes, start, equals) - start,
                            StandardCharsets.US_ASCII);
                    if (key.startsWith("export ")) {
                        key = key.substring(7).trim();
                    }
                    int valueStart = skipSpaces(bytes, equals + 1, end);
                    int valueEnd = end;
                    if (valueEnd - valueStart >= 2
                            && (bytes[valueStart] == '"' || bytes[valueStart] == '\'')
                            && bytes[valueEnd - 1] == bytes[valueStart]) {
                        valueStart++;
                        valueEnd--;
                    }
                    if (key.equals(USERNAME_KEY)) {
                        if (user != null) {
                            throw duplicate(key);
                        }
                        user = decode(bytes, valueStart, valueEnd, lineNumber);
                    } else if (key.equals(PASSWORD_KEY)) {
                        if (pass != null) {
                            throw duplicate(key);
                        }
                        pass = decode(bytes, valueStart, valueEnd, lineNumber);
                    }
                }
                lineStart = lineEnd + 1;
            }
            if (user == null || user.length == 0) {
                throw missing(USERNAME_KEY);
            }
            if (pass == null || pass.length == 0) {
                throw missing(PASSWORD_KEY);
            }
            AdminCredentials credentials = new AdminCredentials(user, pass);
            user = null;
            pass = null;
            return credentials;
        } finally {
            ArrayUtil.wipe(bytes);
            wipe(user);
            wipe(pass);
        }
    }

    // Compares in constant time, so the time taken does not reveal how many
    // leading characters were right. The username is case-sensitive.
    public boolean matches(String enteredUser, char[] enteredPassword) {
        if (username == null || password == null) {
            throw new IllegalStateException("Credentials were already closed.");
        }
        boolean userOk = constantTimeEquals(username, enteredUser.toCharArray());
        boolean passwordOk = constantTimeEquals(password, enteredPassword);
        return userOk & passwordOk;
    }

    @Override
    public void close() {
        wipe(username);
        wipe(password);
        username = null;
        password = null;
    }

    private static boolean constantTimeEquals(char[] expected, char[] actual) {
        int difference = expected.length ^ actual.length;
        int length = Math.max(expected.length, actual.length);
        for (int i = 0; i < length; i++) {
            char a = i < expected.length ? expected[i] : 0;
            char b = i < actual.length ? actual[i] : 0;
            difference |= a ^ b;
        }
        return difference == 0;
    }

    private static char[] decode(byte[] bytes, int start, int end, int lineNumber)
            throws ConfigurationException {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        CharBuffer buffer = null;
        try {
            buffer = decoder.decode(ByteBuffer.wrap(bytes, start, end - start));
            char[] value = new char[buffer.remaining()];
            buffer.get(value);
            return value;
        } catch (CharacterCodingException ex) {
            throw new ConfigurationException(FILE_NAME + " line " + lineNumber
                    + " is not valid UTF-8 text.");
        } finally {
            if (buffer != null && buffer.hasArray()) {
                ArrayUtil.wipe(buffer.array());
            }
        }
    }

    private static ConfigurationException missing(String key) {
        return new ConfigurationException(FILE_NAME + " does not set " + key
                + ". Add a line " + key + "=... (see .env.example).");
    }

    private static ConfigurationException duplicate(String key) {
        return new ConfigurationException(FILE_NAME + " sets " + key
                + " more than once. Keep one line.");
    }

    private static int skipSpaces(byte[] bytes, int from, int to) {
        while (from < to && (bytes[from] == ' ' || bytes[from] == '\t')) {
            from++;
        }
        return from;
    }

    private static int trimEnd(byte[] bytes, int from, int to) {
        while (to > from && (bytes[to - 1] == ' ' || bytes[to - 1] == '\t'
                || bytes[to - 1] == '\r')) {
            to--;
        }
        return to;
    }

    private static int indexOf(byte[] bytes, int from, int to, byte value) {
        for (int i = from; i < to; i++) {
            if (bytes[i] == value) {
                return i;
            }
        }
        return -1;
    }

    private static void wipe(char[] value) {
        if (value != null) {
            ArrayUtil.wipe(value);
        }
    }
}
