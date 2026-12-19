package model;

import java.time.LocalTime;

// The fixed class periods of a teaching day: classes start at 09:00, 10:30,
// 12:00, 13:30 or 15:00 (every 1 h 30 min) and the day ends at 16:30.
// Every class fills whole periods: a theory class one (09:00-10:30), a lab
// usually two (09:00-12:00), so it may only start where it still ends by 16:30.
//
// The administration portal schedules every new or moved class on these
// periods. TeachingDay (09:00-20:00) is unchanged: it is the range the
// optimizer reads, so classes saved before the periods existed still show.
public final class ClassPeriods {
    public static final LocalTime FIRST = LocalTime.of(9, 0);
    public static final int LENGTH_MINUTES = 90;
    public static final int COUNT = 5;
    public static final LocalTime DAY_END = FIRST.plusMinutes((long) LENGTH_MINUTES * COUNT);

    private ClassPeriods() {
    }

    public static LocalTime start(int index) {
        return FIRST.plusMinutes((long) LENGTH_MINUTES * index);
    }

    public static LocalTime end(int index) {
        return start(index).plusMinutes(LENGTH_MINUTES);
    }

    public static boolean isStart(LocalTime time) {
        return indexOf(time) >= 0;
    }

    // The period that starts at this time, or -1.
    public static int indexOf(LocalTime time) {
        for (int i = 0; i < COUNT; i++) {
            if (start(i).equals(time)) {
                return i;
            }
        }
        return -1;
    }

    // The period a time falls in (the first or last one outside the day).
    public static int periodAt(LocalTime time) {
        int minutes = TeachingDay.minutesBetween(FIRST, time);
        return Math.max(0, Math.min(COUNT - 1, Math.floorDiv(minutes, LENGTH_MINUTES)));
    }

    // True when a class at these times follows the periods.
    public static boolean fits(LocalTime start, LocalTime end) {
        return isStart(start) && end.isAfter(start) && !end.isAfter(DAY_END);
    }

    // True when a class of this length may start at this period.
    public static boolean fits(int index, int minutes) {
        return index >= 0 && index < COUNT && !start(index).plusMinutes(minutes).isAfter(DAY_END);
    }

    // The latest period a class of this length may start in, or -1 when it
    // is longer than the whole day.
    public static int lastStartFor(int minutes) {
        for (int i = COUNT - 1; i >= 0; i--) {
            if (fits(i, minutes)) {
                return i;
            }
        }
        return -1;
    }

    // True when a length fills whole periods (90, 180, 270... minutes).
    public static boolean isWhole(int minutes) {
        return minutes > 0 && minutes % LENGTH_MINUTES == 0;
    }

    // A length rounded up to whole periods: 60 -> 90, 120 -> 180.
    public static int roundUp(int minutes) {
        return Math.max(1, (minutes + LENGTH_MINUTES - 1) / LENGTH_MINUTES) * LENGTH_MINUTES;
    }

    // "09:00, 10:30, 12:00, 13:30 or 15:00"
    public static String startsText() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (i > 0) {
                text.append(i == COUNT - 1 ? " or " : ", ");
            }
            text.append(start(i));
        }
        return text.toString();
    }
}
