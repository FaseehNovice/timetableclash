package model;

public record PlacementResult(
        boolean success,
        Timetable timetable,
        String message,
        boolean clash,
        boolean courseAdded) {

    public static PlacementResult rejected(Timetable timetable, String message) {
        return new PlacementResult(false, timetable, message, false, false);
    }
}
