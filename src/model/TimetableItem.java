package model;

public record TimetableItem(
        Offering offering,
        long courseId,
        long requirementId,
        int occurrenceIndex) {
}
