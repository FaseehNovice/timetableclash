package model;

public record Teacher(int id, String name) {
    public static final String PLACEHOLDER_NAME = "TBA";

    public boolean isPlaceholder() {
        return PLACEHOLDER_NAME.equalsIgnoreCase(name);
    }

    public static boolean isPlaceholder(String teacherName) {
        return PLACEHOLDER_NAME.equalsIgnoreCase(teacherName);
    }

    @Override
    public String toString() {
        return name;
    }
}
