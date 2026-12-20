package model;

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
