package model;

public record TimetableItem(TimetableSlot slot, int occurrence) {
    public int courseId() {
        return slot.courseId();
    }

    public int labTheoryId() {
        return slot.labTheoryId();
    }
}
