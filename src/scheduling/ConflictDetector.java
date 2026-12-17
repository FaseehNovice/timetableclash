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
}
