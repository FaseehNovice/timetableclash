package model;

// One lab or theory part of an offering that a teacher is assigned to.
public record TeacherCourse(CourseOffering offering, String sessionType, int scheduledClasses) {
}
