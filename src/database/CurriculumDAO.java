package database;

import datastructures.ArrayList;
import model.Course;
import model.CurriculumEntry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Which courses an intake studies, and in which semester.
public final class CurriculumDAO {

    // semester 0 means every semester.
    public ArrayList<CurriculumEntry> find(Connection connection, int intakeId, int semester)
            throws SQLException {
        String sql = "SELECT cu.intake_id, cu.semester_number, cu.is_compulsory, "
                + "c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "(SELECT COUNT(*) FROM course_offerings co WHERE co.intake_id=cu.intake_id "
                + " AND co.course_id=cu.course_id) AS offerings "
                + "FROM curriculum cu JOIN courses c ON c.course_id=cu.course_id "
                + "WHERE cu.intake_id=? AND (?=0 OR cu.semester_number=?) "
                + "ORDER BY cu.semester_number, cu.is_compulsory DESC, c.course_code";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, intakeId, semester, semester);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<CurriculumEntry> entries = new ArrayList<>();
                while (result.next()) {
                    entries.add(map(result));
                }
                return entries;
            }
        }
    }

    public CurriculumEntry findEntry(Connection connection, int intakeId, int courseId,
                                     boolean lock) throws SQLException {
        String sql = "SELECT cu.intake_id, cu.semester_number, cu.is_compulsory, "
                + "c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "(SELECT COUNT(*) FROM course_offerings co WHERE co.intake_id=cu.intake_id "
                + " AND co.course_id=cu.course_id) AS offerings "
                + "FROM curriculum cu JOIN courses c ON c.course_id=cu.course_id "
                + "WHERE cu.intake_id=? AND cu.course_id=?" + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, intakeId, courseId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? map(result) : null;
            }
        }
    }

    // Courses that are not yet in this intake's curriculum.
    public ArrayList<Course> findCoursesOutside(Connection connection, int intakeId)
            throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours "
                + "FROM courses c WHERE NOT EXISTS (SELECT 1 FROM curriculum cu "
                + "WHERE cu.intake_id=? AND cu.course_id=c.course_id) ORDER BY c.course_code";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intakeId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<Course> courses = new ArrayList<>();
                while (result.next()) {
                    courses.add(new Course(result.getInt(1), result.getString(2),
                            result.getString(3), result.getInt(4), false, 0));
                }
                return courses;
            }
        }
    }

    public void insert(Connection connection, int intakeId, int courseId, int semester,
                       boolean compulsory) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO curriculum (intake_id, course_id, "
                + "semester_number, is_compulsory) VALUES (?,?,?,?)",
                intakeId, courseId, semester, compulsory);
    }

    public int update(Connection connection, int intakeId, int courseId, int semester,
                      boolean compulsory) throws SQLException {
        return SqlUtil.update(connection, "UPDATE curriculum SET semester_number=?, "
                + "is_compulsory=? WHERE intake_id=? AND course_id=?",
                semester, compulsory, intakeId, courseId);
    }

    public int delete(Connection connection, int intakeId, int courseId) throws SQLException {
        return SqlUtil.update(connection,
                "DELETE FROM curriculum WHERE intake_id=? AND course_id=?", intakeId, courseId);
    }

    private static CurriculumEntry map(ResultSet result) throws SQLException {
        Course course = new Course(
                result.getInt("course_id"),
                result.getString("course_code"),
                result.getString("course_title"),
                result.getInt("credit_hours"),
                result.getBoolean("is_compulsory"),
                0);
        return new CurriculumEntry(result.getInt("intake_id"),
                result.getInt("semester_number"), course, result.getInt("offerings"));
    }
}
