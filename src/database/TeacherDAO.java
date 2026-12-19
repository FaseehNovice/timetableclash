package database;

import datastructures.ArrayList;
import model.Teacher;
import model.TeacherSummary;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Teachers for the administration portal. Every method runs on the caller's
// connection, so the service decides what belongs to one transaction.
public final class TeacherDAO {

    public ArrayList<TeacherSummary> findAll(Connection connection) throws SQLException {
        String sql = "SELECT t.teacher_id, t.teacher_name, "
                + "(SELECT COUNT(DISTINCT ta.offering_id) FROM teacher_assignments ta "
                + " WHERE ta.teacher_id=t.teacher_id) AS assigned_courses, "
                + "(SELECT COUNT(*) FROM timetable_slots ts WHERE ts.teacher_id=t.teacher_id) "
                + " AS weekly_classes "
                + "FROM teachers t ORDER BY t.teacher_name";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<TeacherSummary> teachers = new ArrayList<>();
            while (result.next()) {
                teachers.add(new TeacherSummary(
                        new Teacher(result.getInt("teacher_id"), result.getString("teacher_name")),
                        result.getInt("assigned_courses"),
                        result.getInt("weekly_classes")));
            }
            return teachers;
        }
    }

    public ArrayList<Teacher> findTeachers(Connection connection) throws SQLException {
        String sql = "SELECT teacher_id, teacher_name FROM teachers ORDER BY teacher_name";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<Teacher> teachers = new ArrayList<>();
            while (result.next()) {
                teachers.add(new Teacher(result.getInt(1), result.getString(2)));
            }
            return teachers;
        }
    }

    public Teacher find(Connection connection, int teacherId, boolean lock) throws SQLException {
        String sql = "SELECT teacher_id, teacher_name FROM teachers WHERE teacher_id=?"
                + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, teacherId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new Teacher(result.getInt(1), result.getString(2)) : null;
            }
        }
    }

    public boolean nameTaken(Connection connection, String name, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection,
                "SELECT 1 FROM teachers WHERE teacher_name=? AND teacher_id<>?", name, exceptId);
    }

    public int nextId(Connection connection) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COALESCE(MAX(teacher_id),0)+1 FROM teachers");
    }

    public void insert(Connection connection, Teacher teacher) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO teachers (teacher_id, teacher_name) VALUES (?,?)",
                teacher.id(), teacher.name());
    }

    public int update(Connection connection, Teacher teacher) throws SQLException {
        return SqlUtil.update(connection, "UPDATE teachers SET teacher_name=? WHERE teacher_id=?",
                teacher.name(), teacher.id());
    }

    public int delete(Connection connection, int teacherId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM teachers WHERE teacher_id=?", teacherId);
    }

    public int countSlots(Connection connection, int teacherId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM timetable_slots WHERE teacher_id=?", teacherId);
    }

    public int countAssignments(Connection connection, int teacherId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM teacher_assignments WHERE teacher_id=?", teacherId);
    }

    // Moves all of one teacher's assignments and classes to another teacher.
    public void reassignAll(Connection connection, int fromId, int toId) throws SQLException {
        SqlUtil.update(connection,
                "UPDATE teacher_assignments SET teacher_id=? WHERE teacher_id=?", toId, fromId);
        SqlUtil.update(connection,
                "UPDATE timetable_slots SET teacher_id=? WHERE teacher_id=?", toId, fromId);
    }
}
