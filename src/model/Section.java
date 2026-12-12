package model;

public record Section(
        long id,
        long semesterId,
        int semesterNumber,
        long schemeId,
        int capacity) {
}
