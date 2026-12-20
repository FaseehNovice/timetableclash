package model;

public record CourseOffering(
        int id,
        int intakeId,
        String intakeName,
        int courseId,
        String courseCode,
        String courseTitle,
        int semester,
        String sectionName) {

    public String label() {
        return courseCode + " · " + courseTitle + " · " + sectionName;
    }

    @Override
    public String toString() {
        return label();
    }
}
