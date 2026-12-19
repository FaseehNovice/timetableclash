package service.admin;

import datastructures.ArrayUtil;
import config.AdminCredentials;
import config.ConfigurationException;


// Checks the administrator login against the .env file. Credentials are read
// for each attempt and wiped straight after; nothing is stored or logged.
// After five wrong attempts in a row, logins are refused for 30 seconds.
public final class AdminAuthService {
    private static final int MAX_FAILURES = 5;
    private static final long LOCK_MILLIS = 30_000;

    private int failures;
    private long lockedUntil;
    private AdminSession current;

    // Throws ConfigurationException when .env is missing or malformed, and
    // ValidationException when the login is wrong or locked.
    public synchronized AdminSession login(String username, char[] password)
            throws ConfigurationException, ValidationException {
        try {
            long now = System.currentTimeMillis();
            if (now < lockedUntil) {
                long seconds = (lockedUntil - now + 999) / 1000;
                throw new ValidationException("Too many failed attempts. Try again in "
                        + seconds + " second(s).");
            }
            if (username == null || username.isBlank() || password == null
                    || password.length == 0) {
                throw new ValidationException("Enter the username and the password.");
            }
            boolean ok;
            try (AdminCredentials credentials = AdminCredentials.load()) {
                ok = credentials.matches(username.trim(), password);
            }
            if (!ok) {
                failures++;
                if (failures >= MAX_FAILURES) {
                    failures = 0;
                    lockedUntil = now + LOCK_MILLIS;
                    throw new ValidationException("Wrong username or password. Logins are "
                            + "paused for 30 seconds.");
                }
                throw new ValidationException("Wrong username or password.");
            }
            failures = 0;
            if (current != null) {
                current.invalidate();
            }
            current = new AdminSession(username.trim());
            return current;
        } finally {
            if (password != null) {
                ArrayUtil.wipe(password);
            }
        }
    }

    public synchronized void logout(AdminSession session) {
        if (session != null) {
            session.invalidate();
        }
        if (current == session) {
            current = null;
        }
    }
}
