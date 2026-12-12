package model;

import java.time.LocalTime;

/**
 * One scheduled class session. Sessions of the same section and elective group form a
 * "bundle": a student takes all sessions of a course from one bundle.
 */
public record Offering(
        long id,
        long courseId,
        String courseCode,
        String courseTitle,
        long sectionId,
        String sectionName,
        long teacherId,
        String teacherName,
        long roomId,
        String roomName,
        String roomType,
        long requirementId,
        String sessionType,
        int durationMinutes,
        String requiredRoomType,
        String dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        int academicSemester,
        boolean locked,
        boolean active,
        String dataSource,
        String classGroup) {

    public Offering {
        classGroup = classGroup == null ? "" : classGroup.trim();
    }

    /** Identifies the section/group this session belongs to. */
    public String bundleKey() {
        return sectionId + "/" + classGroup;
    }

    /** Section name plus elective group, e.g. "FA23-BCS-A G1". */
    public String sectionLabel() {
        return classGroup.isEmpty() ? sectionName : sectionName + " " + classGroup;
    }
}
