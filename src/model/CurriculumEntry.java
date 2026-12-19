package model;

// One course in an intake's curriculum: the semester it is studied in, and
// whether it is compulsory (course.compulsory()).
public record CurriculumEntry(int intakeId, int semester, Course course, int offeringCount) {
}
