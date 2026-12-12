package model;

public record CourseSessionRequirement(
        long id,
        long courseId,
        String sessionType,
        int durationMinutes,
        int requiredSessions,
        String requiredRoomType,
        String requiredEquipment) {
}
