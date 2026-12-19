package database;

import datastructures.ArrayList;
import model.CourseOffering;
import model.DashboardStats;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Live counts for the administration dashboard, straight from the tables.
public final class DashboardDAO {
    // Offerings of the semester their intake is in now.
    private static final String ACTIVE = "FROM course_offerings co "
            + "JOIN curriculum cu ON cu.intake_id=co.intake_id AND cu.course_id=co.course_id "
            + "JOIN intakes i ON i.intake_id=co.intake_id "
            + "WHERE cu.semester_number=i.current_semester ";

    // A part without a real teacher: no assignment, or the TBA placeholder.
    private static final String PART_WITHOUT_TEACHER = "EXISTS (SELECT 1 FROM lab_theory lt "
            + "WHERE lt.course_id=co.course_id AND NOT EXISTS (SELECT 1 FROM teacher_assignments ta "
            + "JOIN teachers t ON t.teacher_id=ta.teacher_id WHERE ta.offering_id=co.offering_id "
            + "AND ta.lab_theory_id=lt.lab_theory_id AND UPPER(t.teacher_name)<>?))";

    private static final String WITHOUT_SLOTS = "NOT EXISTS (SELECT 1 FROM timetable_slots ts "
            + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
            + "WHERE ts.intake_id=co.intake_id AND ts.section_name=co.section_name "
            + "AND lt.course_id=co.course_id)";

    public DashboardStats load(Connection connection, String placeholderTeacher)
            throws SQLException {
        String placeholder = placeholderTeacher.toUpperCase();
        return new DashboardStats(
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM teachers"),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM courses"),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM programs"),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM intakes"),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) " + ACTIVE),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM timetable_slots"),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) " + ACTIVE
                        + "AND " + PART_WITHOUT_TEACHER, placeholder),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) " + ACTIVE + "AND " + WITHOUT_SLOTS),
                SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM curriculum cu "
                        + "JOIN intakes i ON i.intake_id=cu.intake_id "
                        + "WHERE cu.semester_number=i.current_semester AND NOT EXISTS "
                        + "(SELECT 1 FROM course_offerings co WHERE co.intake_id=cu.intake_id "
                        + "AND co.course_id=cu.course_id)"));
    }

    // Active offerings with a lab/theory part that has no real teacher.
    public ArrayList<CourseOffering> findActiveWithoutTeacher(Connection connection,
                                                              String placeholderTeacher)
            throws SQLException {
        return offerings(connection, OfferingDAO.SELECT
                + "WHERE cu.semester_number=i.current_semester AND " + PART_WITHOUT_TEACHER
                + " ORDER BY i.intake_name, c.course_code, co.section_name",
                placeholderTeacher.toUpperCase());
    }

    // Active offerings that have no class in the timetable.
    public ArrayList<CourseOffering> findActiveWithoutSlots(Connection connection)
            throws SQLException {
        return offerings(connection, OfferingDAO.SELECT
                + "WHERE cu.semester_number=i.current_semester AND " + WITHOUT_SLOTS
                + " ORDER BY i.intake_name, c.course_code, co.section_name");
    }

    private static ArrayList<CourseOffering> offerings(Connection connection, String sql,
                                                       Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, values);
            try (ResultSet result = statement.executeQuery()) {
                return OfferingDAO.mapAll(result);
            }
        }
    }

    // True when the portal's tables (from sql/schema.sql) exist in this database.
    public boolean hasAdminTables(Connection connection) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_schema=DATABASE() "
                + "AND table_name IN ('course_offerings','teacher_assignments','sections')") == 3;
    }
}
