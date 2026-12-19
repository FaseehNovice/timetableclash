package database;

import datastructures.ArrayList;
import model.Section;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

// Sections of an intake. Offerings and timetable classes refer to a section
// by (intake_id, section_name), so a rename or delete always changes them in
// the same transaction.
public final class SectionDAO {
    // Offered courses of the section with a part that has no real teacher
    // (no assignment, or the TBA placeholder), as on the dashboard.
    private static final String WITHOUT_TEACHER = "(SELECT COUNT(*) FROM course_offerings co "
            + "WHERE co.intake_id=s.intake_id AND co.section_name=s.section_name "
            + "AND EXISTS (SELECT 1 FROM lab_theory lt WHERE lt.course_id=co.course_id "
            + "AND NOT EXISTS (SELECT 1 FROM teacher_assignments ta "
            + "JOIN teachers t ON t.teacher_id=ta.teacher_id WHERE ta.offering_id=co.offering_id "
            + "AND ta.lab_theory_id=lt.lab_theory_id AND UPPER(t.teacher_name)<>?)))";

    private static final String SELECT = "SELECT s.section_id, s.intake_id, i.intake_name, "
            + "i.current_semester, s.section_name, "
            + "(SELECT COUNT(*) FROM course_offerings co WHERE co.intake_id=s.intake_id "
            + "AND co.section_name=s.section_name) AS courses, "
            + "(SELECT COUNT(*) FROM timetable_slots ts WHERE ts.intake_id=s.intake_id "
            + "AND ts.section_name=s.section_name) AS classes, "
            + WITHOUT_TEACHER + " AS without_teacher "
            + "FROM sections s JOIN intakes i ON i.intake_id=s.intake_id ";

    // intakeId 0 = every intake.
    public ArrayList<Section> find(Connection connection, int intakeId, String placeholder)
            throws SQLException {
        String sql = SELECT + "WHERE (?=0 OR s.intake_id=?) ORDER BY i.intake_year DESC, "
                + "i.intake_name, s.section_name";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, placeholder, intakeId, intakeId);
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    public Section findOne(Connection connection, int sectionId, String placeholder)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                SELECT + "WHERE s.section_id=?")) {
            SqlUtil.bind(statement, placeholder, sectionId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<Section> rows = mapAll(result);
                return rows.isEmpty() ? null : rows.get(0);
            }
        }
    }

    // Locks the section row so two administrators cannot change it at once.
    public boolean lock(Connection connection, int sectionId) throws SQLException {
        return SqlUtil.exists(connection,
                "SELECT 1 FROM sections WHERE section_id=? FOR UPDATE", sectionId);
    }

    // The intake a section name belongs to, or 0 when no section has it.
    public int intakeOf(Connection connection, String name) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT intake_id FROM sections WHERE section_name=?", name);
    }

    public boolean nameTaken(Connection connection, String name, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection,
                "SELECT 1 FROM sections WHERE section_name=? AND section_id<>?", name, exceptId);
    }

    public ArrayList<String> names(Connection connection, int intakeId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT section_name FROM sections WHERE intake_id=? ORDER BY section_name")) {
            statement.setInt(1, intakeId);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<String> names = new ArrayList<>();
                while (result.next()) {
                    names.add(result.getString(1));
                }
                return names;
            }
        }
    }

    // The elective groups of a section: "FA23-BCS-A G1", "FA23-BCS-A G2"...
    public ArrayList<Section> groupsOf(Connection connection, int intakeId, String base,
                                       String placeholder) throws SQLException {
        String sql = SELECT + "WHERE s.intake_id=? AND s.section_name LIKE ? "
                + "ORDER BY s.section_name";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, placeholder, intakeId, SqlUtil.likePrefix(base + " "));
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    public int insert(Connection connection, int intakeId, String name) throws SQLException {
        return SqlUtil.insertReturningKey(connection,
                "INSERT INTO sections (intake_id, section_name) VALUES (?,?)", intakeId, name);
    }

    // Moves the section's offerings and classes to another (existing)
    // section of the same intake.
    public void moveContents(Connection connection, int intakeId, String from, String to)
            throws SQLException {
        SqlUtil.update(connection, "UPDATE course_offerings SET section_name=? "
                + "WHERE intake_id=? AND section_name=?", to, intakeId, from);
        SqlUtil.update(connection, "UPDATE timetable_slots SET section_name=? "
                + "WHERE intake_id=? AND section_name=?", to, intakeId, from);
    }

    // Deletes the section's classes, then its offerings' teacher assignments,
    // then its offerings. Returns the number of classes deleted.
    public int deleteContents(Connection connection, int intakeId, String name)
            throws SQLException {
        int classes = SqlUtil.update(connection, "DELETE FROM timetable_slots "
                + "WHERE intake_id=? AND section_name=?", intakeId, name);
        SqlUtil.update(connection, "DELETE ta FROM teacher_assignments ta "
                + "JOIN course_offerings co ON co.offering_id=ta.offering_id "
                + "WHERE co.intake_id=? AND co.section_name=?", intakeId, name);
        SqlUtil.update(connection, "DELETE FROM course_offerings "
                + "WHERE intake_id=? AND section_name=?", intakeId, name);
        return classes;
    }

    public int delete(Connection connection, int sectionId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM sections WHERE section_id=?", sectionId);
    }

    // Sections that hold no offering and no class; deleted with their intake.
    public int deleteEmpty(Connection connection, int intakeId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM sections s WHERE s.intake_id=? "
                + "AND NOT EXISTS (SELECT 1 FROM course_offerings co "
                + "WHERE co.intake_id=s.intake_id AND co.section_name=s.section_name) "
                + "AND NOT EXISTS (SELECT 1 FROM timetable_slots ts "
                + "WHERE ts.intake_id=s.intake_id AND ts.section_name=s.section_name)",
                intakeId);
    }

    private static ArrayList<Section> mapAll(ResultSet result) throws SQLException {
        ArrayList<Section> rows = new ArrayList<>();
        while (result.next()) {
            rows.add(new Section(result.getInt("section_id"), result.getInt("intake_id"),
                    result.getString("intake_name"), result.getInt("current_semester"),
                    result.getString("section_name"), result.getInt("courses"),
                    result.getInt("classes"), result.getInt("without_teacher")));
        }
        return rows;
    }
}
