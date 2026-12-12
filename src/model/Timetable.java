package model;

import java.util.ArrayList;
import java.util.List;

public final class Timetable {
    private double optimizationScore;
    private List<TimetableItem> items;

    public Timetable(double optimizationScore, List<TimetableItem> items) {
        this.optimizationScore = optimizationScore;
        this.items = new ArrayList<>(items);
    }

    public Timetable copy() {
        return new Timetable(optimizationScore, items);
    }

    public double optimizationScore() {
        return optimizationScore;
    }

    public List<TimetableItem> items() {
        return List.copyOf(items);
    }

    public void setOptimizationScore(double optimizationScore) {
        this.optimizationScore = optimizationScore;
    }

    public void setItems(List<TimetableItem> items) {
        this.items = new ArrayList<>(items);
    }
}
