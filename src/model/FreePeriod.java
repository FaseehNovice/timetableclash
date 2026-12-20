package model;

import java.time.LocalTime;

public record FreePeriod(String dayOfWeek, LocalTime start, LocalTime end) {
    public int minutes() {
        return TeachingDay.minutesBetween(start, end);
    }
}
