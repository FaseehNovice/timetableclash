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

    public ArrayList<Intake> findAll() throws SQLException {
        String sql = "SELECT i.intake_id, i.intake_name, i.intake_year, i.current_semester, "
                + "p.program_name FROM intakes i "
                + "JOIN programs p ON p.program_id=i.program_id "
                + "ORDER BY i.intake_year DESC, i.intake_name";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            ArrayList<Intake> intakes = new ArrayList<>();
            while (result.next()) {
                intakes.add(new Intake(
                        result.getInt("intake_id"),
                        result.getString("intake_name"),
                        result.getInt("intake_year"),
                        result.getInt("current_semester"),
                        result.getString("program_name")));
            }
            return intakes;
        }
    }
}
