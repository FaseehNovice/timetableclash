package model;

// A section of an intake (FA24-BCS-A) or an elective group of one
// (FA23-BCS-A G1), with what it holds now: offered courses, timetable classes
// and offered courses that still miss a teacher for a part.
public record Section(
        int id,
        int intakeId,
        String intakeName,
        int currentSemester,
        String name,
        int courses,
        int classes,
        int coursesWithoutTeacher) {

    // "FA23-BCS-A G1" -> "FA23-BCS-A"; a section is its own base.
    public String baseName() {
        return baseOf(name);
    }

    public boolean isGroup() {
        return !baseName().equals(name);
    }

    public boolean isEmpty() {
        return courses == 0 && classes == 0;
    }

    // Same rule as the clash checks: a group is "<base> <group>".
    public static String baseOf(String sectionName) {
        int space = sectionName.indexOf(' ');
        return space < 0 ? sectionName : sectionName.substring(0, space);
    }

    @Override
    public String toString() {
        return name;
    }
}
