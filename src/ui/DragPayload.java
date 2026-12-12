package ui;

import model.TimetableItem;

/**
 * What is being dragged onto the timetable: a whole course (from a course card
 * or the course list) or one session block already on the timetable.
 */
public record DragPayload(Kind kind, long courseId, long requirementId, int occurrence) {
    public enum Kind { COURSE, SESSION }

    private static final String PREFIX = "timetable-drag:";

    public static DragPayload course(long courseId) {
        return new DragPayload(Kind.COURSE, courseId, 0, 0);
    }

    public static DragPayload session(TimetableItem item) {
        return new DragPayload(Kind.SESSION, item.courseId(),
                item.requirementId(), item.occurrenceIndex());
    }

    public boolean matches(TimetableItem item) {
        return kind == Kind.SESSION
                && item.courseId() == courseId
                && item.requirementId() == requirementId
                && item.occurrenceIndex() == occurrence;
    }

    public String encode() {
        return PREFIX + kind + ":" + courseId + ":" + requirementId + ":" + occurrence;
    }

    /** Returns null for text that is not a timetable drag payload. */
    public static DragPayload decode(String text) {
        if (text == null || !text.startsWith(PREFIX)) {
            return null;
        }
        String[] parts = text.substring(PREFIX.length()).split(":");
        if (parts.length != 4) {
            return null;
        }
        try {
            return new DragPayload(Kind.valueOf(parts[0]), Long.parseLong(parts[1]),
                    Long.parseLong(parts[2]), Integer.parseInt(parts[3]));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
