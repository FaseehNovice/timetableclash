package database;

import datastructures.ArrayList;
import datastructures.HashMap;
import model.CourseOffering;
import model.TeacherAssignment;
import model.TeacherCourse;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Course offerings (a curriculum course offered to one section) and the
// teacher assigned to each lab/theory part of an offering.
public final class OfferingDAO {
    static final String SELECT = "SELECT co.offering_id, co.intake_id, i.intake_name, "
            + "co.course_id, c.course_code, c.course_title, cu.semester_number, co.section_name "
            + "FROM course_offerings co "
            + "JOIN intakes i ON i.intake_id=co.intake_id "
            + "JOIN courses c ON c.course_id=co.course_id "
            + "JOIN curriculum cu ON cu.intake_id=co.intake_id AND cu.course_id=co.course_id ";

    // semester 0 means every semester.
    public ArrayList<CourseOffering> find(Connection connection, int intakeId, int semester)
            throws SQLException {
        String sql = SELECT + "WHERE co.intake_id=? AND (?=0 OR cu.semester_number=?) "
                + "ORDER BY cu.semester_number, c.course_code, co.section_name";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, intakeId, semester, semester);
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    public CourseOffering findOne(Connection connection, int offeringId, boolean lock)
            throws SQLException {
        String sql = SELECT + "WHERE co.offering_id=?" + (lock ? " FOR UPDATE OF co" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, offeringId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<CourseOffering> rows = mapAll(result);
                return rows.isEmpty() ? null : rows.get(0);
            }
        }
    }

    public boolean exists(Connection connection, int intakeId, int courseId, String section,
                          int exceptId) throws SQLException {
        return SqlUtil.exists(connection, "SELECT 1 FROM course_offerings WHERE intake_id=? "
                + "AND course_id=? AND section_name=? AND offering_id<>?",
                intakeId, courseId, section, exceptId);
    }

    public int insert(Connection connection, int intakeId, int courseId, String section)
            throws SQLException {
        return SqlUtil.insertReturningKey(connection, "INSERT INTO course_offerings "
                + "(intake_id, course_id, section_name) VALUES (?,?,?)",
                intakeId, courseId, section);
    }

    public int updateSection(Connection connection, int offeringId, String section)
            throws SQLException {
        return SqlUtil.update(connection,
                "UPDATE course_offerings SET section_name=? WHERE offering_id=?",
                section, offeringId);
    }

    public int delete(Connection connection, int offeringId) throws SQLException {
        SqlUtil.update(connection, "DELETE FROM teacher_assignments WHERE offering_id=?",
                offeringId);
        return SqlUtil.update(connection, "DELETE FROM course_offerings WHERE offering_id=?",
                offeringId);
    }

    // Section labels used by an intake, in offerings or in the timetable.
    // ----- Teacher assignments -----

    // Assignments of every offering of an intake (semester 0 = all semesters).
    public ArrayList<TeacherAssignment> findAssignments(Connection connection, int intakeId,
                                                        int semester) throws SQLException {
        String sql = "SELECT ta.assignment_id, ta.offering_id, ta.lab_theory_id, "
                + "lt.session_type, ta.teacher_id, t.teacher_name "
                + "FROM teacher_assignments ta "
                + "JOIN course_offerings co ON co.offering_id=ta.offering_id "
                + "JOIN curriculum cu ON cu.intake_id=co.intake_id AND cu.course_id=co.course_id "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ta.lab_theory_id "
                + "JOIN teachers t ON t.teacher_id=ta.teacher_id "
                + "WHERE co.intake_id=? AND (?=0 OR cu.semester_number=?) "
                + "ORDER BY ta.offering_id, lt.session_type DESC";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, intakeId, semester, semester);
            try (ResultSet result = statement.executeQuery()) {
                return mapAssignments(result);
            }
        }
    }

    public ArrayList<TeacherAssignment> findAssignmentsOf(Connection connection, int offeringId)
            throws SQLException {
        String sql = "SELECT ta.assignment_id, ta.offering_id, ta.lab_theory_id, "
                + "lt.session_type, ta.teacher_id, t.teacher_name "
                + "FROM teacher_assignments ta "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ta.lab_theory_id "
                + "JOIN teachers t ON t.teacher_id=ta.teacher_id "
                + "WHERE ta.offering_id=? ORDER BY lt.session_type DESC";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, offeringId);
            try (ResultSet result = statement.executeQuery()) {
                return mapAssignments(result);
            }
        }
    }

    public TeacherAssignment findAssignment(Connection connection, int offeringId,
                                            int labTheoryId) throws SQLException {
        for (TeacherAssignment assignment : findAssignmentsOf(connection, offeringId)) {
            if (assignment.labTheoryId() == labTheoryId) {
                return assignment;
            }
        }
        return null;
    }

    public void saveAssignment(Connection connection, int offeringId, int courseId,
                               int labTheoryId, int teacherId) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO teacher_assignments (offering_id, course_id, "
                + "lab_theory_id, teacher_id) VALUES (?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE teacher_id=VALUES(teacher_id)",
                offeringId, courseId, labTheoryId, teacherId);
    }

    public int deleteAssignment(Connection connection, int offeringId, int labTheoryId)
            throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM teacher_assignments "
                + "WHERE offering_id=? AND lab_theory_id=?", offeringId, labTheoryId);
    }

    // Every offering part a teacher is assigned to, with its classes this week.
    public ArrayList<TeacherCourse> findForTeacher(Connection connection, int teacherId)
            throws SQLException {
        String sql = "SELECT co.offering_id, co.intake_id, i.intake_name, co.course_id, "
                + "c.course_code, c.course_title, cu.semester_number, co.section_name, "
                + "lt.session_type, (SELECT COUNT(*) FROM timetable_slots ts "
                + " WHERE ts.intake_id=co.intake_id AND ts.section_name=co.section_name "
                + " AND ts.lab_theory_id=ta.lab_theory_id) AS classes "
                + "FROM teacher_assignments ta "
                + "JOIN course_offerings co ON co.offering_id=ta.offering_id "
                + "JOIN intakes i ON i.intake_id=co.intake_id "
                + "JOIN courses c ON c.course_id=co.course_id "
                + "JOIN curriculum cu ON cu.intake_id=co.intake_id AND cu.course_id=co.course_id "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ta.lab_theory_id "
                + "WHERE ta.teacher_id=? ORDER BY i.intake_name, c.course_code, co.section_name, "
                + "lt.session_type DESC";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, teacherId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<TeacherCourse> courses = new ArrayList<>();
                while (result.next()) {
                    CourseOffering offering = new CourseOffering(
                            result.getInt("offering_id"),
                            result.getInt("intake_id"),
                            result.getString("intake_name"),
                            result.getInt("course_id"),
                            result.getString("course_code"),
                            result.getString("course_title"),
                            result.getInt("semester_number"),
                            result.getString("section_name"));
                    courses.add(new TeacherCourse(offering, result.getString("session_type"),
                            result.getInt("classes")));
                }
                return courses;
            }
        }
    }

    // Timetable classes per offering of an intake: offering id -> count.
    public HashMap<Integer, Integer> countSlotsPerOffering(Connection connection, int intakeId)
            throws SQLException {
        String sql = "SELECT co.offering_id, COUNT(ts.slot_id) FROM course_offerings co "
                + "JOIN lab_theory lt ON lt.course_id=co.course_id "
                + "JOIN timetable_slots ts ON ts.lab_theory_id=lt.lab_theory_id "
                + " AND ts.intake_id=co.intake_id AND ts.section_name=co.section_name "
                + "WHERE co.intake_id=? GROUP BY co.offering_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intakeId);
            try (ResultSet result = statement.executeQuery()) {
                HashMap<Integer, Integer> counts = new HashMap<>();
                while (result.next()) {
                    counts.put(result.getInt(1), result.getInt(2));
                }
                return counts;
            }
        }
    }

    static ArrayList<CourseOffering> mapAll(ResultSet result) throws SQLException {
        ArrayList<CourseOffering> offerings = new ArrayList<>();
        while (result.next()) {
            offerings.add(new CourseOffering(
                    result.getInt("offering_id"),
                    result.getInt("intake_id"),
                    result.getString("intake_name"),
                    result.getInt("course_id"),
                    result.getString("course_code"),
                    result.getString("course_title"),
                    result.getInt("semester_number"),
                    result.getString("section_name")));
        }
        return offerings;
    }

    private static ArrayList<TeacherAssignment> mapAssignments(ResultSet result)
            throws SQLException {
        ArrayList<TeacherAssignment> assignments = new ArrayList<>();
        while (result.next()) {
            assignments.add(new TeacherAssignment(
                    result.getInt("assignment_id"),
                    result.getInt("offering_id"),
                    result.getInt("lab_theory_id"),
                    result.getString("session_type"),
                    result.getInt("teacher_id"),
                    result.getString("teacher_name")));
        }
        return assignments;
    }
}
