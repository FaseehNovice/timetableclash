package database;

import datastructures.ArrayList;
import model.LabTheory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// The lab and theory parts of a course, for the administration portal.
// The optimizer keeps reading them through CourseDAO.findLabTheory.
public final class LabTheoryDAO {
    private static final String SELECT = "SELECT lab_theory_id, course_id, session_type, "
            + "duration_minutes, sessions_per_week FROM lab_theory ";

    public ArrayList<LabTheory> findForCourse(Connection connection, int courseId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                SELECT + "WHERE course_id=? ORDER BY session_type DESC, lab_theory_id")) {
            statement.setInt(1, courseId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<LabTheory> parts = new ArrayList<>();
                while (result.next()) {
                    parts.add(map(result));
                }
                return parts;
            }
        }
    }

    public LabTheory find(Connection connection, int labTheoryId, boolean lock)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                SELECT + "WHERE lab_theory_id=?" + (lock ? " FOR UPDATE" : ""))) {
            statement.setInt(1, labTheoryId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? map(result) : null;
            }
        }
    }

    public boolean typeTaken(Connection connection, int courseId, String type, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection, "SELECT 1 FROM lab_theory WHERE course_id=? "
                + "AND session_type=? AND lab_theory_id<>?", courseId, type, exceptId);
    }

    public int insert(Connection connection, LabTheory part) throws SQLException {
        return SqlUtil.insertReturningKey(connection, "INSERT INTO lab_theory (course_id, "
                + "session_type, duration_minutes, sessions_per_week) VALUES (?,?,?,?)",
                part.courseId(), part.sessionType(), part.durationMinutes(),
                part.sessionsPerWeek());
    }

    public int update(Connection connection, LabTheory part) throws SQLException {
        return SqlUtil.update(connection, "UPDATE lab_theory SET session_type=?, "
                + "duration_minutes=?, sessions_per_week=? WHERE lab_theory_id=?",
                part.sessionType(), part.durationMinutes(), part.sessionsPerWeek(), part.id());
    }

    // Parts whose length is not a multiple of periodMinutes, with the length
    // rounded up to whole periods.
    public ArrayList<model.PartChange> findNotWhole(Connection connection, int periodMinutes)
            throws SQLException {
        String sql = "SELECT lt.lab_theory_id, c.course_code, lt.session_type, "
                + "lt.duration_minutes FROM lab_theory lt "
                + "JOIN courses c ON c.course_id=lt.course_id "
                + "WHERE MOD(lt.duration_minutes, ?)<>0 ORDER BY c.course_code, lt.session_type";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, periodMinutes);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<model.PartChange> parts = new ArrayList<>();
                while (result.next()) {
                    int minutes = result.getInt(4);
                    int whole = Math.max(1, (minutes + periodMinutes - 1) / periodMinutes)
                            * periodMinutes;
                    parts.add(new model.PartChange(result.getInt(1), result.getString(2),
                            result.getString(3), minutes, whole));
                }
                return parts;
            }
        }
    }

    public int setDuration(Connection connection, int labTheoryId, int minutes)
            throws SQLException {
        return SqlUtil.update(connection, "UPDATE lab_theory SET duration_minutes=? "
                + "WHERE lab_theory_id=?", minutes, labTheoryId);
    }

    public int delete(Connection connection, int labTheoryId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM lab_theory WHERE lab_theory_id=?",
                labTheoryId);
    }

    public int deleteForCourse(Connection connection, int courseId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM lab_theory WHERE course_id=?", courseId);
    }

    public int countSlots(Connection connection, int labTheoryId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM timetable_slots WHERE lab_theory_id=?", labTheoryId);
    }

    public int countAssignments(Connection connection, int labTheoryId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM teacher_assignments WHERE lab_theory_id=?", labTheoryId);
    }

    // The most classes of this part any one section has in the timetable.
    public int mostScheduledInOneSection(Connection connection, int labTheoryId)
            throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COALESCE(MAX(n),0) FROM (SELECT COUNT(*) n "
                + "FROM timetable_slots WHERE lab_theory_id=? GROUP BY intake_id, section_name) x",
                labTheoryId);
    }

    private static LabTheory map(ResultSet result) throws SQLException {
        return new LabTheory(
                result.getInt("lab_theory_id"),
                result.getInt("course_id"),
                result.getString("session_type"),
                result.getInt("duration_minutes"),
                result.getInt("sessions_per_week"));
    }
}
