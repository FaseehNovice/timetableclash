package model;

import java.time.LocalTime;

public record TimetableSlot(
        int id,
        int courseId,
        String courseTitle,
        int labTheoryId,
        String sessionType,
        int durationMinutes,
        int teacherId,
        String teacherName,
        int semesterNumber,
        String sectionName,
        String dayOfWeek,
        LocalTime startTime,
        LocalTime endTime) {

    public boolean isLab() {
        return "LAB".equalsIgnoreCase(sessionType);
    }
}
