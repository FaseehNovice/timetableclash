package model;

import java.time.LocalTime;

public record ScheduleMetrics(
        int activeDays,
        int totalClasses,
        int idleGapMinutes,
        LocalTime earliestStart,
        LocalTime latestFinish,
        int occupiedMinutes,
        double score) {
}
