package model;

public record Section(
        int id,
        int intakeId,
        String intakeName,
        int currentSemester,
        String name,
        int courses,
        int classes,
        int coursesWithoutTeacher) {

    public String baseName() {
        return baseOf(name);
    }

    public boolean isGroup() {
        return !baseName().equals(name);
    }

    public boolean isEmpty() {
        return courses == 0 && classes == 0;
    }

    public static String baseOf(String sectionName) {
        int space = sectionName.indexOf(' ');
        return space < 0 ? sectionName : sectionName.substring(0, space);
    }

    @Override
    public String toString() {
        return name;
    }
}
