package model;

// A teacher with how much they teach: the course parts assigned to them and
// their classes in the weekly timetable.
public record TeacherSummary(Teacher teacher, int assignedCourses, int weeklyClasses) {
}
