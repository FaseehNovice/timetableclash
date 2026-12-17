package scheduling;

import model.TimetableSlot;

public final class ConflictDetector {
    private ConflictDetector() {
    }

    public static boolean overlaps(TimetableSlot left, TimetableSlot right) {
        if (!left.dayOfWeek().equalsIgnoreCase(right.dayOfWeek())) {
            return false;
        }
        return left.startTime().isBefore(right.endTime())
                && right.startTime().isBefore(left.endTime());
    }

    public static boolean teacherClash(TimetableSlot left, TimetableSlot right) {
        return overlaps(left, right) && sameTeacher(left, right);
    }

    private static boolean sameTeacher(TimetableSlot left, TimetableSlot right) {
        return left.teacherId() == right.teacherId()
                && !isUnassigned(left.teacherName());
    }

    public static boolean isUnassigned(String teacherName) {
        return teacherName == null || teacherName.isBlank()
                || teacherName.trim().equalsIgnoreCase("TBA");
    }
}
