package model;

import java.time.LocalTime;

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

    public static int indexOf(LocalTime time) {
        for (int i = 0; i < COUNT; i++) {
            if (start(i).equals(time)) {
                return i;
            }
        }
        return -1;
    }

    public static int periodAt(LocalTime time) {
        int minutes = TeachingDay.minutesBetween(FIRST, time);
        return Math.max(0, Math.min(COUNT - 1, Math.floorDiv(minutes, LENGTH_MINUTES)));
    }

    public static boolean fits(LocalTime start, LocalTime end) {
        return isStart(start) && end.isAfter(start) && !end.isAfter(DAY_END);
    }

    public static boolean fits(int index, int minutes) {
        return index >= 0 && index < COUNT && !start(index).plusMinutes(minutes).isAfter(DAY_END);
    }

    public static int lastStartFor(int minutes) {
        for (int i = COUNT - 1; i >= 0; i--) {
            if (fits(i, minutes)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isWhole(int minutes) {
        return minutes > 0 && minutes % LENGTH_MINUTES == 0;
    }

    public static int roundUp(int minutes) {
        return Math.max(1, (minutes + LENGTH_MINUTES - 1) / LENGTH_MINUTES) * LENGTH_MINUTES;
    }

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
