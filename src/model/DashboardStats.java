package model;

// Counts for the dashboard. "Active" offerings are those of the semester
// their intake is in now.
public record DashboardStats(
        int teachers,
        int courses,
        int programs,
        int intakes,
        int activeOfferings,
        int scheduledClasses,
        int offeringsWithoutTeacher,
        int offeringsWithoutSlots,
        int curriculumCoursesNotOffered) {
}
