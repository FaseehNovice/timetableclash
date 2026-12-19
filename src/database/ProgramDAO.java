package database;

import datastructures.ArrayList;
import model.Program;
import model.ProgramSummary;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class ProgramDAO {

    public ArrayList<ProgramSummary> findAll(Connection connection) throws SQLException {
        String sql = "SELECT p.program_id, p.program_name, "
                + "(SELECT COUNT(*) FROM intakes i WHERE i.program_id=p.program_id) AS intakes "
                + "FROM programs p ORDER BY p.program_name";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<ProgramSummary> programs = new ArrayList<>();
            while (result.next()) {
                programs.add(new ProgramSummary(
                        new Program(result.getInt("program_id"), result.getString("program_name")),
                        result.getInt("intakes")));
            }
            return programs;
        }
    }

    public Program find(Connection connection, int programId, boolean lock) throws SQLException {
        String sql = "SELECT program_id, program_name FROM programs WHERE program_id=?"
                + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, programId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new Program(result.getInt(1), result.getString(2)) : null;
            }
        }
    }

    public boolean nameTaken(Connection connection, String name, int exceptId)
            throws SQLException {
        return SqlUtil.exists(connection,
                "SELECT 1 FROM programs WHERE program_name=? AND program_id<>?", name, exceptId);
    }

    public int nextId(Connection connection) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COALESCE(MAX(program_id),0)+1 FROM programs");
    }

    public void insert(Connection connection, Program program) throws SQLException {
        SqlUtil.update(connection, "INSERT INTO programs (program_id, program_name) VALUES (?,?)",
                program.id(), program.name());
    }

    public int update(Connection connection, Program program) throws SQLException {
        return SqlUtil.update(connection, "UPDATE programs SET program_name=? WHERE program_id=?",
                program.name(), program.id());
    }

    public int delete(Connection connection, int programId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM programs WHERE program_id=?", programId);
    }

    public int countIntakes(Connection connection, int programId) throws SQLException {
        return SqlUtil.queryInt(connection,
                "SELECT COUNT(*) FROM intakes WHERE program_id=?", programId);
    }
}
