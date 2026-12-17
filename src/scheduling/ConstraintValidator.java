package scheduling;

import datastructures.ArrayList;
import model.TeachingDay;
import model.TimetableSlot;

public final class ConstraintValidator {
    private ConstraintValidator() {
    }

    public static boolean isCompatible(TimetableSlot slot, ArrayList<TimetableSlot> chosen,
                                       ArrayList<TimetableSlot> busySlots, int studentSemester) {
        if (!isValidSlot(slot, studentSemester)) {
            return false;
        }
        for (TimetableSlot existing : chosen) {
            if (ConflictDetector.overlaps(slot, existing)) {
                return false;
            }
        }
        for (TimetableSlot busy : busySlots) {
            if (ConflictDetector.teacherClash(slot, busy)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidSlot(TimetableSlot slot, int studentSemester) {
        if (slot.semesterNumber() > studentSemester
                || slot.startTime().isBefore(TeachingDay.START)
                || slot.endTime().isAfter(TeachingDay.END)
                || !slot.startTime().isBefore(slot.endTime())
                || slot.durationMinutes() <= 0
                || slot.durationMinutes() % 30 != 0) {
            return false;
        }
        int minutes = TeachingDay.minutesBetween(slot.startTime(), slot.endTime());
        return minutes == slot.durationMinutes()
                && slot.startTime().getMinute() % 30 == 0
                && slot.endTime().getMinute() % 30 == 0;
    }
}
