package scheduling;

import model.TimetableItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds sessions in a timetable that overlap each other (student clashes). */
public final class ClashAnalyzer {
    private ClashAnalyzer() {
    }

    /** Maps every clashing session to the sessions it overlaps. */
    public static Map<TimetableItem, List<TimetableItem>> findClashes(
            List<TimetableItem> items) {
        Map<TimetableItem, List<TimetableItem>> clashes = new LinkedHashMap<>();
        for (int i = 0; i < items.size(); i++) {
            for (int j = i + 1; j < items.size(); j++) {
                TimetableItem left = items.get(i);
                TimetableItem right = items.get(j);
                if (ConflictDetector.overlaps(left.offering(), right.offering())) {
                    clashes.computeIfAbsent(left, ignored -> new ArrayList<>()).add(right);
                    clashes.computeIfAbsent(right, ignored -> new ArrayList<>()).add(left);
                }
            }
        }
        return clashes;
    }

    public static List<TimetableItem> clashesWith(TimetableItem item,
                                                  List<TimetableItem> items) {
        List<TimetableItem> result = new ArrayList<>();
        for (TimetableItem other : items) {
            if (!other.equals(item)
                    && ConflictDetector.overlaps(item.offering(), other.offering())) {
                result.add(other);
            }
        }
        return result;
    }
}
