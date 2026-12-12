package database;

import model.*;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class OfferingDAO {
    private static final String SELECT_OFFERING =
            "SELECT o.offering_id, o.course_id, c.course_code, c.course_title, "
                    + "o.section_id, s.section_name, o.teacher_id, t.teacher_name, "
                    + "o.room_id, r.room_name, r.room_type, "
                    + "o.session_requirement_id, csr.session_type, csr.duration_minutes, "
                    + "csr.required_room_type, o.day_of_week, o.start_time, o.end_time, "
                    + "o.academic_semester, o.is_locked, "
                    + "CASE WHEN o.status='ACTIVE' AND c.is_active=TRUE "
                    + "AND t.is_active=TRUE AND r.is_active=TRUE THEN TRUE ELSE FALSE END AS is_active, "
                    + "o.data_source, o.class_group "
                    + "FROM course_offerings o "
                    + "JOIN courses c ON c.course_id=o.course_id "
                    + "JOIN sections s ON s.section_id=o.section_id "
                    + "JOIN semesters sem ON sem.semester_id=s.semester_id "
                    + "JOIN teachers t ON t.teacher_id=o.teacher_id "
                    + "JOIN rooms r ON r.room_id=o.room_id "
                    + "JOIN course_session_requirements csr "
                    + "ON csr.requirement_id=o.session_requirement_id ";

    private static final String VALIDITY_CLAUSES =
            " AND o.status='ACTIVE' AND c.is_active=TRUE AND t.is_active=TRUE "
                    + "AND r.is_active=TRUE AND (r.room_type=csr.required_room_type "
                    + "OR (csr.required_room_type='CLASSROOM' AND r.room_type='LAB')) "
                    + "AND TIMESTAMPDIFF(MINUTE,o.start_time,o.end_time)=csr.duration_minutes "
                    + "AND o.start_time>=TIME('" + TeachingDay.START + ":00') "
                    + "AND o.end_time<=TIME('" + TeachingDay.END + ":00') "
                    + "AND EXISTS(SELECT 1 FROM teacher_availability ta "
                    + "WHERE ta.teacher_id=o.teacher_id AND ta.day_of_week=o.day_of_week "
                    + "AND ta.is_available=TRUE AND ta.start_time<=o.start_time "
                    + "AND ta.end_time>=o.end_time) "
                    + "AND EXISTS(SELECT 1 FROM room_availability ra "
                    + "WHERE ra.room_id=o.room_id AND ra.day_of_week=o.day_of_week "
                    + "AND ra.is_available=TRUE AND ra.start_time<=o.start_time "
                    + "AND ra.end_time>=o.end_time)";

    private final DatabaseConnection database;

    public OfferingDAO(DatabaseConnection database) {
        this.database = database;
    }

    public List<Offering> findCandidateOfferings(
            long sectionId, long schemeId, List<Long> courseIds)
            throws SQLException {
        if (courseIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(courseIds.size(), "?"));
        String sql = SELECT_OFFERING
                + " JOIN sections own ON own.section_id=? "
                + "JOIN semesters own_sem ON own_sem.semester_id=own.semester_id "
                + "WHERE sem.semester_number<=own_sem.semester_number "
                + "AND s.is_active=TRUE "
                + "AND o.academic_semester=sem.semester_number "
                + "AND o.is_locked=FALSE "
                + "AND o.course_id IN (" + placeholders + ")" + VALIDITY_CLAUSES
                + " ORDER BY o.course_id, (o.section_id<>own.section_id), "
                + "(sem.semester_number<>own_sem.semester_number), s.section_name, "
                + "o.class_group, o.session_requirement_id, o.day_of_week, o.start_time";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setLong(index++, sectionId);
            for (Long courseId : courseIds) {
                statement.setLong(index++, courseId);
            }
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    public List<Offering> findExistingAllocations(long selectedSectionId)
            throws SQLException {
        String sql = SELECT_OFFERING
                + " WHERE s.semester_id<>("
                + "SELECT selected.semester_id FROM sections selected "
                + "WHERE selected.section_id=?)"
                + VALIDITY_CLAUSES
                + " ORDER BY o.day_of_week, o.start_time";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, selectedSectionId);
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    private List<Offering> mapAll(ResultSet result) throws SQLException {
        List<Offering> offerings = new ArrayList<>();
        while (result.next()) {
            offerings.add(map(result));
        }
        return offerings;
    }

    private static Offering map(ResultSet result) throws SQLException {
        return new Offering(
                result.getLong("offering_id"),
                result.getLong("course_id"),
                result.getString("course_code"),
                result.getString("course_title"),
                result.getLong("section_id"),
                result.getString("section_name"),
                result.getLong("teacher_id"),
                result.getString("teacher_name"),
                result.getLong("room_id"),
                result.getString("room_name"),
                result.getString("room_type"),
                result.getLong("session_requirement_id"),
                result.getString("session_type"),
                result.getInt("duration_minutes"),
                result.getString("required_room_type"),
                result.getString("day_of_week"),
                result.getTime("start_time").toLocalTime(),
                result.getTime("end_time").toLocalTime(),
                result.getInt("academic_semester"),
                result.getBoolean("is_locked"),
                result.getBoolean("is_active"),
                result.getString("data_source"),
                result.getString("class_group"));
    }
}
