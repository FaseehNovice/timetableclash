package scheduling;

import model.*;

public final class ConflictDetector {
    private ConflictDetector() {
    }

    public static boolean overlaps(Offering left, Offering right) {
        if (!left.dayOfWeek().equalsIgnoreCase(right.dayOfWeek())) {
            return false;
        }
        return left.startTime().isBefore(right.endTime())
                && right.startTime().isBefore(left.endTime());
    }

    public static boolean conflicts(Offering left, Offering right) {
        if (!overlaps(left, right)) {
            return false;
        }
        return sameTeacher(left, right) || left.roomId() == right.roomId();
    }

    public static String conflictReason(Offering left, Offering right) {
        if (!overlaps(left, right)) {
            return null;
        }
        if (sameTeacher(left, right)) {
            return "Instructor conflict with " + right.courseCode()
                    + " at " + right.startTime();
        }
        if (left.roomId() == right.roomId()) {
            return "Room conflict with " + right.courseCode()
                    + " at " + right.startTime();
        }
        return null;
    }

    /** A teacher not yet assigned ("TBA") is a placeholder, not one person. */
    private static boolean sameTeacher(Offering left, Offering right) {
        return left.teacherId() == right.teacherId()
                && !isUnassigned(left.teacherName());
    }

    public static boolean isUnassigned(String teacherName) {
        return teacherName == null || teacherName.isBlank()
                || teacherName.trim().equalsIgnoreCase("TBA");
    }
}
