package database;

import model.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class ProgramDAO {
    private final DatabaseConnection database;

    public ProgramDAO(DatabaseConnection database) {
        this.database = database;
    }

    public List<AcademicScheme> findAllSchemes() throws SQLException {
        String sql = "SELECT scheme_id, scheme_name, admission_batch, academic_year "
                + "FROM academic_schemes ORDER BY academic_year DESC, scheme_name";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            List<AcademicScheme> schemes = new ArrayList<>();
            while (result.next()) {
                schemes.add(mapScheme(result));
            }
            return schemes;
        }
    }

    public Section findDefaultSection(long schemeId) throws SQLException {
        String sql = "SELECT s.section_id, s.semester_id, "
                + "sem.semester_number, sem.scheme_id, s.student_capacity "
                + "FROM sections s "
                + "JOIN semesters sem ON sem.semester_id=s.semester_id "
                + "JOIN academic_schemes acs ON acs.scheme_id=sem.scheme_id "
                + "WHERE sem.scheme_id=? AND sem.semester_number=acs.current_semester "
                + "AND s.is_active=TRUE ORDER BY s.section_name LIMIT 1";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, schemeId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                return mapSection(result);
            }
        }
    }

    private AcademicScheme mapScheme(ResultSet result) throws SQLException {
        return new AcademicScheme(
                result.getLong("scheme_id"),
                result.getString("scheme_name"),
                result.getString("admission_batch"),
                result.getInt("academic_year"));
    }

    private Section mapSection(ResultSet result) throws SQLException {
        return new Section(
                result.getLong("section_id"),
                result.getLong("semester_id"),
                result.getInt("semester_number"),
                result.getLong("scheme_id"),
                result.getInt("student_capacity"));
    }
}
