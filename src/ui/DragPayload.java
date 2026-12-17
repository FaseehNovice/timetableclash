package ui;

import model.TimetableItem;

public record DragPayload(Kind kind, int courseId, int labTheoryId, int occurrence) {
    public enum Kind { COURSE, SESSION }

    private static final String PREFIX = "timetable-drag:";

    public static DragPayload course(int courseId) {
        return new DragPayload(Kind.COURSE, courseId, 0, 0);
    }

    public static DragPayload session(TimetableItem item) {
        return new DragPayload(Kind.SESSION, item.courseId(), item.labTheoryId(),
                item.occurrence());
    }

    public boolean matches(TimetableItem item) {
        return kind == Kind.SESSION
                && item.courseId() == courseId
                && item.labTheoryId() == labTheoryId
                && item.occurrence() == occurrence;
    }

    public String encode() {
        return PREFIX + kind + ":" + courseId + ":" + labTheoryId + ":" + occurrence;
    }

    public static DragPayload decode(String text) {
        if (text == null || !text.startsWith(PREFIX)) {
            return null;
        }
        String[] parts = text.substring(PREFIX.length()).split(":");
        if (parts.length != 4) {
            return null;
        }
        try {
            return new DragPayload(Kind.valueOf(parts[0]), Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
