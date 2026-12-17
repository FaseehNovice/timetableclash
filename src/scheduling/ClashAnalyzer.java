package scheduling;

import datastructures.ArrayList;
import datastructures.HashMap;
import model.TimetableItem;

public final class ClashAnalyzer {
    private ClashAnalyzer() {
    }

    public static HashMap<TimetableItem, ArrayList<TimetableItem>> findClashes(
            ArrayList<TimetableItem> items) {
        HashMap<TimetableItem, ArrayList<TimetableItem>> clashes = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            for (int j = i + 1; j < items.size(); j++) {
                TimetableItem left = items.get(i);
                TimetableItem right = items.get(j);
                if (ConflictDetector.overlaps(left.slot(), right.slot())) {
                    listFor(clashes, left).add(right);
                    listFor(clashes, right).add(left);
                }
            }
        }
        return clashes;
    }

    private static ArrayList<TimetableItem> listFor(
            HashMap<TimetableItem, ArrayList<TimetableItem>> clashes, TimetableItem item) {
        ArrayList<TimetableItem> list = clashes.get(item);
        if (list == null) {
            list = new ArrayList<>(2);
            clashes.put(item, list);
        }
        return list;
    }

    public static ArrayList<TimetableItem> clashesWith(TimetableItem item,
                                                       ArrayList<TimetableItem> items) {
        ArrayList<TimetableItem> result = new ArrayList<>();
        for (TimetableItem other : items) {
            if (!other.equals(item) && ConflictDetector.overlaps(item.slot(), other.slot())) {
                result.add(other);
            }
        }
        return result;
    }
}
