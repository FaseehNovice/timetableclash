package model;

// A saved timetable slot with the intake and course code the portal shows.
public record AdminSlot(TimetableSlot slot, int intakeId, String intakeName, String courseCode) {
    public int id() {
        return slot.id();
    }
}
