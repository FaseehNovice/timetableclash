package model;

// A course with how often other tables use it.
public record CourseSummary(Course course, int sessionParts, int curriculumEntries,
                            int timetableSlots) {
}
