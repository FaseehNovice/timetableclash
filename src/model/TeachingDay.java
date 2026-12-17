package model;

import java.time.LocalTime;

public final class TeachingDay {
    public static final LocalTime START = LocalTime.of(9, 0);
    public static final LocalTime END = LocalTime.of(20, 0);
    private static final String[] DAYS = {
            "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"};

    private TeachingDay() {
    }

    public static int dayCount() {
        return DAYS.length;
    }

    public static String day(int index) {
        return DAYS[index];
    }

    public static int minutesBetween(LocalTime a, LocalTime b) {
        return (b.toSecondOfDay() - a.toSecondOfDay()) / 60;
    }

    public static int indexOf(String day) {
        for (int i = 0; i < DAYS.length; i++) {
            if (DAYS[i].equalsIgnoreCase(day)) {
                return i;
            }
        }
        return -1;
    }
}
