package ai;

public final class AdvisorException extends Exception {
    public enum Reason {
        NOT_CONFIGURED,
        RATE_LIMITED,
        BUSY,
        OFFLINE,
        BLOCKED,
        FAILED
    }

    private final Reason reason;
    private final int retryAfterSeconds;

    public AdvisorException(Reason reason, String message) {
        this(reason, message, 0);
    }

    public AdvisorException(Reason reason, String message, int retryAfterSeconds) {
        super(message);
        this.reason = reason;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public Reason reason() {
        return reason;
    }

    public int retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
