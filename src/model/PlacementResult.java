package model;

/**
 * Outcome of dropping a course onto the timetable.
 *
 * @param success     whether the timetable changed
 * @param timetable   the resulting timetable (unchanged when not successful)
 * @param message     user-facing description
 * @param clash       the placed session overlaps another session
 * @param courseAdded the course was not in the timetable before the drop
 */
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
