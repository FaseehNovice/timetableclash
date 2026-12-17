package model;

import java.time.LocalTime;

public record ScheduleMetrics(
        int activeDays,
        int idleGapMinutes,
        LocalTime earliestStart,
        LocalTime latestFinish,
        double score) {
}
