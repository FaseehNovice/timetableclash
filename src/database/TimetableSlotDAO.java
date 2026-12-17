package database;

import datastructures.ArrayList;
import model.Intake;
import model.TeachingDay;
import model.TimetableSlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class TimetableSlotDAO {
    private static final String SELECT_SLOT =
            "SELECT ts.slot_id, lt.course_id, c.course_title, ts.lab_theory_id, "
                    + "lt.session_type, lt.duration_minutes, ts.teacher_id, t.teacher_name, "
                    + "i.current_semester AS semester_number, ts.section_name, "
                    + "ts.day_of_week, ts.start_time, ts.end_time "
                    + "FROM timetable_slots ts "
                    + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                    + "JOIN courses c ON c.course_id=lt.course_id "
                    + "JOIN teachers t ON t.teacher_id=ts.teacher_id "
                    + "JOIN intakes i ON i.intake_id=ts.intake_id ";

    private static final String VALID_SLOT =
            " AND TIMESTAMPDIFF(MINUTE, ts.start_time, ts.end_time)=lt.duration_minutes"
                    + " AND ts.start_time>=TIME('" + TeachingDay.START + ":00')"
                    + " AND ts.end_time<=TIME('" + TeachingDay.END + ":00')";

    private final DatabaseConnection database;

    public TimetableSlotDAO(DatabaseConnection database) {
        this.database = database;
    }

    public ArrayList<TimetableSlot> findSlots(Intake intake, ArrayList<Integer> courseIds)
            throws SQLException {
        if (courseIds.isEmpty()) {
            return new ArrayList<>();
        }
        String sql = SELECT_SLOT
                + "JOIN intakes own ON own.intake_id=? "
                + "WHERE i.program_id=own.program_id "
                + "AND i.current_semester<=own.current_semester "
                + "AND lt.course_id IN (" + SqlUtil.placeholders(courseIds.size()) + ")"
                + VALID_SLOT
                + " ORDER BY lt.course_id, (ts.intake_id<>own.intake_id), ts.section_name, "
                + "ts.lab_theory_id, ts.day_of_week, ts.start_time";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setInt(index++, intake.id());
            for (Integer courseId : courseIds) {
                statement.setInt(index++, courseId);
            }
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    public ArrayList<TimetableSlot> findBusySlots(Intake intake) throws SQLException {
        String sql = SELECT_SLOT
                + "WHERE ts.intake_id<>?"
                + VALID_SLOT
                + " ORDER BY ts.day_of_week, ts.start_time";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intake.id());
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    private static ArrayList<TimetableSlot> mapAll(ResultSet result) throws SQLException {
        ArrayList<TimetableSlot> slots = new ArrayList<>();
        while (result.next()) {
            slots.add(new TimetableSlot(
                    result.getInt("slot_id"),
                    result.getInt("course_id"),
                    result.getString("course_title"),
                    result.getInt("lab_theory_id"),
                    result.getString("session_type"),
                    result.getInt("duration_minutes"),
                    result.getInt("teacher_id"),
                    result.getString("teacher_name"),
                    result.getInt("semester_number"),
                    result.getString("section_name"),
                    result.getString("day_of_week"),
                    result.getTime("start_time").toLocalTime(),
                    result.getTime("end_time").toLocalTime()));
        }
        return slots;
    }
}
