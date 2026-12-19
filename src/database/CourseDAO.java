package database;

import datastructures.ArrayList;
import model.Course;
import model.CourseSummary;
import model.Intake;
import model.LabTheory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class CourseDAO {
    private final DatabaseConnection database;

    public CourseDAO(DatabaseConnection database) {
        this.database = database;
    }

    // For the administration portal, whose services pass their own Connection
    // to every method so several calls can share one transaction.
    public CourseDAO() {
        this(null);
    }

    public ArrayList<Course> findCourses(Intake intake) throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "cu.is_compulsory FROM courses c "
                + "JOIN curriculum cu ON cu.course_id=c.course_id "
                + "WHERE cu.intake_id=? AND cu.semester_number=? "
                + "ORDER BY cu.is_compulsory DESC, c.course_code";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intake.id());
            statement.setInt(2, intake.currentSemester());
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<Course> courses = new ArrayList<>();
                while (result.next()) {
                    courses.add(new Course(
                            result.getInt("course_id"),
                            result.getString("course_code"),
                            result.getString("course_title"),
                            result.getInt("credit_hours"),
                            result.getBoolean("is_compulsory"),
                            0));
                }
                return courses;
            }
        }
    }

    public ArrayList<Course> findEarlierCourses(Intake intake) throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "MIN(i.current_semester) AS semester_number "
                + "FROM timetable_slots ts "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                + "JOIN courses c ON c.course_id=lt.course_id "
                + "JOIN intakes i ON i.intake_id=ts.intake_id "
                + "JOIN intakes own ON own.intake_id=? "
                + "WHERE i.program_id=own.program_id "
                + "AND i.current_semester<own.current_semester "
                + "GROUP BY c.course_id, c.course_code, c.course_title, c.credit_hours "
                + "ORDER BY semester_number, c.course_code";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intake.id());
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<Course> courses = new ArrayList<>();
                while (result.next()) {
                    courses.add(new Course(
                            result.getInt("course_id"),
                            result.getString("course_code"),
                            result.getString("course_title"),
                            result.getInt("credit_hours"),
                            false,
                            result.getInt("semester_number")));
                }
                return courses;
            }
        }
    }

    public ArrayList<LabTheory> findLabTheory(ArrayList<Integer> courseIds) throws SQLException {
        if (courseIds.isEmpty()) {
            return new ArrayList<>();
        }
        try (Connection connection = database.getConnection()) {
            return findLabTheory(connection, courseIds);
        }
    }

    public ArrayList<LabTheory> findLabTheory(Connection connection, ArrayList<Integer> courseIds)
            throws SQLException {
        ArrayList<LabTheory> labTheories = new ArrayList<>();
        if (courseIds.isEmpty()) {
            return labTheories;
        }
        String sql = "SELECT lab_theory_id, course_id, session_type, duration_minutes, "
                + "sessions_per_week FROM lab_theory "
                + "WHERE course_id IN (" + SqlUtil.placeholders(courseIds.size()) + ") "
                + "ORDER BY course_id, lab_theory_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < courseIds.size(); i++) {
                statement.setInt(i + 1, courseIds.get(i));
            }
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    labTheories.add(new LabTheory(
                            result.getInt("lab_theory_id"),
                            result.getInt("course_id"),
                            result.getString("session_type"),
                            result.getInt("duration_minutes"),
                            result.getInt("sessions_per_week")));
                }
                return labTheories;
            }
        }
    }

    // ----- Administration portal -----

    public ArrayList<CourseSummary> findAllSummaries(Connection connection) throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "(SELECT COUNT(*) FROM lab_theory lt WHERE lt.course_id=c.course_id) AS parts, "
                + "(SELECT COUNT(*) FROM curriculum cu WHERE cu.course_id=c.course_id) AS entries, "
                + "(SELECT COUNT(*) FROM timetable_slots ts JOIN lab_theory lt "
                + " ON lt.lab_theory_id=ts.lab_theory_id WHERE lt.course_id=c.course_id) AS slots "
                + "FROM courses c ORDER BY c.course_code";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<CourseSummary> courses = new ArrayList<>();
            while (result.next()) {
                courses.add(new CourseSummary(mapCourse(result),
                        result.getInt("parts"), result.getInt("entries"), result.getInt("slots")));
            }
            return courses;
        }
    }

    public Course find(Connection connection, int courseId, boolean lock) throws SQLException {
        String sql = "SELECT course_id, course_code, course_title, credit_hours FROM courses "
                + "WHERE course_id=?" + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, courseId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? mapCourse(result) : null;
            }
        }
    }

    public boolean codeTaken(Connection connection, String code, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection,
                "SELECT 1 FROM courses WHERE course_code=? AND course_id<>?", code, exceptId);
    }

    public int nextId(Connection connection) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COALESCE(MAX(course_id),0)+1 FROM courses");
    }

    public void insert(Connection connection, Course course) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO courses (course_id, course_code, course_title, "
                + "credit_hours) VALUES (?,?,?,?)",
                course.id(), course.code(), course.title(), course.creditHours());
    }

    public int update(Connection connection, Course course) throws SQLException {
        return SqlUtil.update(connection, "UPDATE courses SET course_code=?, course_title=?, "
                + "credit_hours=? WHERE course_id=?",
                course.code(), course.title(), course.creditHours(), course.id());
    }

    public int delete(Connection connection, int courseId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM courses WHERE course_id=?", courseId);
    }

    public int countCurriculum(Connection connection, int courseId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM curriculum WHERE course_id=?", courseId);
    }

    public int countSlots(Connection connection, int courseId) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM timetable_slots ts "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id WHERE lt.course_id=?",
                courseId);
    }

    private static Course mapCourse(ResultSet result) throws SQLException {
        return new Course(
                result.getInt("course_id"),
                result.getString("course_code"),
                result.getString("course_title"),
                result.getInt("credit_hours"),
                false,
                0);
    }
}
