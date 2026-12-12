package database;

import model.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class CourseDAO {
    private final DatabaseConnection database;

    public CourseDAO(DatabaseConnection database) {
        this.database = database;
    }

    public List<Course> findCourses(long schemeId, long semesterId) throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "c.course_type, c.department, c.description, sc.is_compulsory, "
                + "sc.course_category FROM courses c "
                + "JOIN scheme_courses sc ON sc.course_id=c.course_id "
                + "WHERE sc.scheme_id=? AND sc.semester_id=? AND c.is_active=TRUE "
                + "ORDER BY sc.is_compulsory DESC, c.course_code";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, schemeId);
            statement.setLong(2, semesterId);
            try (ResultSet result = statement.executeQuery()) {
                List<Course> courses = new ArrayList<>();
                while (result.next()) {
                    courses.add(new Course(
                            result.getLong("course_id"),
                            result.getString("course_code"),
                            result.getString("course_title"),
                            result.getInt("credit_hours"),
                            result.getString("course_type"),
                            result.getString("department"),
                            result.getString("description"),
                            result.getBoolean("is_compulsory"),
                            result.getString("course_category")));
                }
                return courses;
            }
        }
    }

    /**
     * Courses taught this term to earlier semesters than the given section's, each
     * tagged with the earliest semester that has it.
     */
    public List<Course> findEarlierCourses(long sectionId) throws SQLException {
        String sql = "SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "c.course_type, c.department, c.description, "
                + "MIN(sem.semester_number) AS semester_number "
                + "FROM course_offerings o "
                + "JOIN courses c ON c.course_id=o.course_id "
                + "JOIN sections s ON s.section_id=o.section_id "
                + "JOIN semesters sem ON sem.semester_id=s.semester_id "
                + "JOIN sections own ON own.section_id=? "
                + "JOIN semesters own_sem ON own_sem.semester_id=own.semester_id "
                + "WHERE sem.semester_number<own_sem.semester_number "
                + "AND o.status='ACTIVE' AND o.is_locked=FALSE "
                + "AND s.is_active=TRUE AND c.is_active=TRUE "
                + "GROUP BY c.course_id, c.course_code, c.course_title, c.credit_hours, "
                + "c.course_type, c.department, c.description "
                + "ORDER BY semester_number, c.course_code";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, sectionId);
            try (ResultSet result = statement.executeQuery()) {
                List<Course> courses = new ArrayList<>();
                while (result.next()) {
                    Course course = new Course(
                            result.getLong("course_id"),
                            result.getString("course_code"),
                            result.getString("course_title"),
                            result.getInt("credit_hours"),
                            result.getString("course_type"),
                            result.getString("department"),
                            result.getString("description"),
                            false, null);
                    courses.add(Course.fromEarlierSemester(course,
                            result.getInt("semester_number")));
                }
                return courses;
            }
        }
    }

    public List<CourseSessionRequirement> findRequirements(List<Long> courseIds)
            throws SQLException {
        if (courseIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(courseIds.size(), "?"));
        String sql = "SELECT requirement_id, course_id, session_type, duration_minutes, "
                + "required_sessions, required_room_type, required_equipment "
                + "FROM course_session_requirements WHERE course_id IN (" + placeholders + ") "
                + "ORDER BY course_id, requirement_id";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < courseIds.size(); i++) {
                statement.setLong(i + 1, courseIds.get(i));
            }
            try (ResultSet result = statement.executeQuery()) {
                List<CourseSessionRequirement> requirements = new ArrayList<>();
                while (result.next()) {
                    requirements.add(mapRequirement(result));
                }
                return requirements;
            }
        }
    }

    private CourseSessionRequirement mapRequirement(ResultSet result) throws SQLException {
        return new CourseSessionRequirement(
                result.getLong("requirement_id"),
                result.getLong("course_id"),
                result.getString("session_type"),
                result.getInt("duration_minutes"),
                result.getInt("required_sessions"),
                result.getString("required_room_type"),
                result.getString("required_equipment"));
    }
}
