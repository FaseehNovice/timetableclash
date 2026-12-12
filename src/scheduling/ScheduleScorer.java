package scheduling;

import model.*;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ScheduleScorer {
    private static final LocalTime OPERATING_START = TeachingDay.START;

    private ScheduleScorer() {
    }

    public static ScheduleMetrics score(List<TimetableItem> items) {
        Map<String, List<Offering>> byDay = new HashMap<>();
        Set<String> days = new HashSet<>();
        LocalTime earliest = TeachingDay.END;
        LocalTime latest = TeachingDay.START;
        int occupiedMinutes = 0;
        int idleGapMinutes = 0;
        int latePenalty = 0;

        for (TimetableItem item : items) {
            Offering offering = item.offering();
            days.add(offering.dayOfWeek());
            byDay.computeIfAbsent(offering.dayOfWeek(), ignored -> new ArrayList<>())
                    .add(offering);
            earliest = earliest.isBefore(offering.startTime())
                    ? earliest : offering.startTime();
            latest = latest.isAfter(offering.endTime())
                    ? latest : offering.endTime();
            occupiedMinutes += (int) Duration.between(
                    offering.startTime(), offering.endTime()).toMinutes();
            if (offering.startTime().isAfter(LocalTime.of(15, 0))) {
                latePenalty += (int) Duration.between(
                        LocalTime.of(15, 0), offering.startTime()).toMinutes();
            }
        }

        for (List<Offering> dayOffers : byDay.values()) {
            dayOffers.sort(Comparator.comparing(Offering::startTime));
            for (int i = 1; i < dayOffers.size(); i++) {
                long gap = Duration.between(
                        dayOffers.get(i - 1).endTime(),
                        dayOffers.get(i).startTime()).toMinutes();
                if (gap > 0) {
                    idleGapMinutes += (int) gap;
                }
            }
        }

        int earliestOffset = (int) Duration.between(
                OPERATING_START, earliest).toMinutes();
        int latestOffset = (int) Duration.between(
                OPERATING_START, latest).toMinutes();
        double score = days.size() * 10000.0
                + idleGapMinutes * 100.0
                + latePenalty * 20.0
                + earliestOffset * 2.0
                + latestOffset;

        return new ScheduleMetrics(
                days.size(),
                items.size(),
                idleGapMinutes,
                earliest,
                latest,
                occupiedMinutes,
                score);
    }
}
