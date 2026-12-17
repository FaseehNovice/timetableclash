package model;

import datastructures.HashSet;

public record EditSnapshot(Timetable timetable, HashSet<Integer> selectedCourseIds) {
    public EditSnapshot {
        selectedCourseIds = new HashSet<>(selectedCourseIds);
    }

    public HashSet<Integer> selection() {
        return new HashSet<>(selectedCourseIds);
    }
}
