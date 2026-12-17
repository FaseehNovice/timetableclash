package model;

public record OptimizationResult(
        Timetable timetable,
        ScheduleMetrics metrics,
        boolean clashFree,
        String problem) {
}
