package model;

import java.time.LocalTime;
import java.util.List;

/**
 * Teaching days and hours. The CUI Lahore timetable runs 08:30-20:30; every slot is
 * shifted by +30 minutes on import, so classes fall between 09:00 and 20:00.
 */
public final class TeachingDay {
    public static final LocalTime START = LocalTime.of(9, 0);
    public static final LocalTime END = LocalTime.of(20, 0);
    public static final List<String> DAYS = List.of(
            "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY");

    private TeachingDay() {
    }
}
