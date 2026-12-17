package database;

import datastructures.ArrayList;
import model.Course;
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
        ArrayList<LabTheory> labTheories = new ArrayList<>();
        if (courseIds.isEmpty()) {
            return labTheories;
        }
        String sql = "SELECT lab_theory_id, course_id, session_type, duration_minutes, "
                + "sessions_per_week FROM lab_theory "
                + "WHERE course_id IN (" + SqlUtil.placeholders(courseIds.size()) + ") "
                + "ORDER BY course_id, lab_theory_id";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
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
}
