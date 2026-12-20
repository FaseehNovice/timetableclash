package model;

public record AdminSlot(TimetableSlot slot, int intakeId, String intakeName, String courseCode) {
    public int id() {
        return slot.id();
    }
}
