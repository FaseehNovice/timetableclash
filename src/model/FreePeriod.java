package model;

import java.time.LocalTime;

// A stretch of the teaching day in which a teacher has no class.
public record FreePeriod(String dayOfWeek, LocalTime start, LocalTime end) {
    public int minutes() {
        return TeachingDay.minutesBetween(start, end);
    }
}
