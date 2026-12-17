package scheduling;

import datastructures.ArrayList;
import datastructures.HashMap;
import model.ScheduleMetrics;
import model.TeachingDay;
import model.TimetableItem;
import model.TimetableSlot;

import java.time.LocalTime;
import java.util.Comparator;

public final class ScheduleScorer {
    private static final LocalTime LATE = LocalTime.of(15, 0);

    private ScheduleScorer() {
    }

    public static ScheduleMetrics score(ArrayList<TimetableItem> items) {
        HashMap<String, ArrayList<TimetableSlot>> byDay = new HashMap<>();
        LocalTime earliest = TeachingDay.END;
        LocalTime latest = TeachingDay.START;
        int latePenalty = 0;

        for (TimetableItem item : items) {
            TimetableSlot slot = item.slot();
            ArrayList<TimetableSlot> day = byDay.get(slot.dayOfWeek());
            if (day == null) {
                day = new ArrayList<>();
                byDay.put(slot.dayOfWeek(), day);
            }
            day.add(slot);
            if (slot.startTime().isBefore(earliest)) {
                earliest = slot.startTime();
            }
            if (slot.endTime().isAfter(latest)) {
                latest = slot.endTime();
            }
            if (slot.startTime().isAfter(LATE)) {
                latePenalty += TeachingDay.minutesBetween(LATE, slot.startTime());
            }
        }

        int idleGapMinutes = 0;
        for (ArrayList<TimetableSlot> daySlots : byDay.values()) {
            daySlots.sort(new ByStartTime());
            for (int i = 1; i < daySlots.size(); i++) {
                int gap = TeachingDay.minutesBetween(
                        daySlots.get(i - 1).endTime(), daySlots.get(i).startTime());
                if (gap > 0) {
                    idleGapMinutes += gap;
                }
            }
        }

        int activeDays = byDay.size();
        int earliestOffset = TeachingDay.minutesBetween(TeachingDay.START, earliest);
        int latestOffset = TeachingDay.minutesBetween(TeachingDay.START, latest);
        double score = activeDays * 10000.0
                + idleGapMinutes * 100.0
                + latePenalty * 20.0
                + earliestOffset * 2.0
                + latestOffset;

        return new ScheduleMetrics(activeDays, idleGapMinutes, earliest, latest, score);
    }

    private static final class ByStartTime implements Comparator<TimetableSlot> {
        @Override
        public int compare(TimetableSlot a, TimetableSlot b) {
            return a.startTime().compareTo(b.startTime());
        }
    }
}
