package service.admin;

import java.time.LocalDateTime;

// The signed-in administrator. It lives only in memory, so restarting the
// application always asks for the login again. After logout every service
// call made with this session is refused.
public final class AdminSession {
    private final String username;
    private final LocalDateTime startedAt = LocalDateTime.now();
    private volatile boolean active = true;

    AdminSession(String username) {
        this.username = username;
    }

    public String username() {
        return username;
    }

    public LocalDateTime startedAt() {
        return startedAt;
    }

    public boolean isActive() {
        return active;
    }

    public void requireActive() {
        if (!active) {
            throw new SecurityException("The administrator session has ended. Sign in again.");
        }
    }

    void invalidate() {
        active = false;
    }
}
