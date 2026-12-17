package model;

import datastructures.ArrayList;

public final class Timetable {
    private final ArrayList<TimetableItem> items;

    public Timetable(ArrayList<TimetableItem> items) {
        this.items = items.copy();
    }

    public static Timetable empty() {
        return new Timetable(new ArrayList<>());
    }

    public ArrayList<TimetableItem> items() {
        return items.copy();
    }

    public int size() {
        return items.size();
    }
}
