package model;

import java.util.LinkedHashSet;
import java.util.Set;

/** One undo/redo step: the timetable and which courses were selected. */
public record EditSnapshot(Timetable timetable, Set<Long> selectedCourseIds) {
    public EditSnapshot {
        timetable = timetable.copy();
        selectedCourseIds = Set.copyOf(selectedCourseIds);
    }

    public EditSnapshot copy() {
        return new EditSnapshot(timetable.copy(), selectedCourseIds);
    }

    public Set<Long> mutableSelection() {
        return new LinkedHashSet<>(selectedCourseIds);
    }
}
