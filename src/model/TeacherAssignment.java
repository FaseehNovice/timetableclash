package model;

public record TeacherAssignment(
        int id,
        int offeringId,
        int labTheoryId,
        String sessionType,
        int teacherId,
        String teacherName) {

    public boolean isPlaceholder() {
        return Teacher.isPlaceholder(teacherName);
    }
}
