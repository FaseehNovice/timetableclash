package database;

import datastructures.ArrayList;
import model.Intake;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class IntakeDAO {
    private final DatabaseConnection database;

    public IntakeDAO(DatabaseConnection database) {
        this.database = database;
    }

    // For the administration portal, whose services pass their own Connection
    // to every method so several calls can share one transaction.
    public IntakeDAO() {
        this(null);
    }

    public ArrayList<Intake> findAll() throws SQLException {
        try (Connection connection = database.getConnection()) {
            return findAll(connection);
        }
    }

    // Locks every intake row: taken first by changes to the whole timetable,
    // in the same order as single saves (intake first).
    public void lockAll(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT intake_id FROM intakes ORDER BY intake_id FOR UPDATE");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                result.getInt(1);
            }
        }
    }

    public ArrayList<Intake> findAll(Connection connection) throws SQLException {
        String sql = "SELECT i.intake_id, i.intake_name, i.intake_year, i.current_semester, "
                + "i.program_id, p.program_name FROM intakes i "
                + "JOIN programs p ON p.program_id=i.program_id "
                + "ORDER BY i.intake_year DESC, i.intake_name";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<Intake> intakes = new ArrayList<>();
            while (result.next()) {
                intakes.add(map(result));
            }
            return intakes;
        }
    }

    public Intake find(Connection connection, int intakeId, boolean lock) throws SQLException {
        String sql = "SELECT i.intake_id, i.intake_name, i.intake_year, i.current_semester, "
                + "i.program_id, p.program_name FROM intakes i "
                + "JOIN programs p ON p.program_id=i.program_id WHERE i.intake_id=?"
                + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, intakeId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? map(result) : null;
            }
        }
    }

    public boolean nameTaken(Connection connection, int programId, String name, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection, "SELECT 1 FROM intakes WHERE program_id=? "
                + "AND intake_name=? AND intake_id<>?", programId, name, exceptId);
    }

    public int nextId(Connection connection) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COALESCE(MAX(intake_id),0)+1 FROM intakes");
    }

    public void insert(Connection connection, int id, int programId, String name, int year,
                       int semester) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO intakes (intake_id, program_id, intake_name, "
                + "intake_year, current_semester) VALUES (?,?,?,?,?)",
                id, programId, name, year, semester);
    }

    public int update(Connection connection, int id, int programId, String name, int year,
                      int semester) throws SQLException {
        return SqlUtil.update(connection, "UPDATE intakes SET program_id=?, intake_name=?, "
                + "intake_year=?, current_semester=? WHERE intake_id=?",
                programId, name, year, semester, id);
    }

    public int delete(Connection connection, int intakeId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM intakes WHERE intake_id=?", intakeId);
    }

    public int countCurriculum(Connection connection, int intakeId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM curriculum WHERE intake_id=?", intakeId);
    }

    public int countOfferings(Connection connection, int intakeId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM course_offerings WHERE intake_id=?", intakeId);
    }

    public int countSlots(Connection connection, int intakeId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM timetable_slots WHERE intake_id=?", intakeId);
    }

    private static Intake map(ResultSet result) throws SQLException {
        return new Intake(
                result.getInt("intake_id"),
                result.getString("intake_name"),
                result.getInt("intake_year"),
                result.getInt("current_semester"),
                result.getString("program_name"),
                result.getInt("program_id"));
    }
}
