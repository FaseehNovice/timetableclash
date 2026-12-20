package ai;

public record AdvisorMessage(String role, String text) {
    public static final String USER = "user";
    public static final String MODEL = "model";

    public static AdvisorMessage user(String text) {
        return new AdvisorMessage(USER, text);
    }

    public static AdvisorMessage model(String text) {
        return new AdvisorMessage(MODEL, text);
    }

    public boolean fromUser() {
        return USER.equals(role);
    }
}
