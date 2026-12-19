package database;

import datastructures.ArrayList;
import model.AdminSlot;
import model.Intake;
import model.TeachingDay;
import model.TimetableSlot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;

public final class TimetableSlotDAO {
    private static final String SELECT_SLOT =
            "SELECT ts.slot_id, lt.course_id, c.course_title, ts.lab_theory_id, "
                    + "lt.session_type, lt.duration_minutes, ts.teacher_id, t.teacher_name, "
                    + "i.current_semester AS semester_number, ts.section_name, "
                    + "ts.day_of_week, ts.start_time, ts.end_time "
                    + "FROM timetable_slots ts "
                    + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                    + "JOIN courses c ON c.course_id=lt.course_id "
                    + "JOIN teachers t ON t.teacher_id=ts.teacher_id "
                    + "JOIN intakes i ON i.intake_id=ts.intake_id ";

    private static final String VALID_SLOT =
            " AND TIMESTAMPDIFF(MINUTE, ts.start_time, ts.end_time)=lt.duration_minutes"
                    + " AND ts.start_time>=TIME('" + TeachingDay.START + ":00')"
                    + " AND ts.end_time<=TIME('" + TeachingDay.END + ":00')";

    private final DatabaseConnection database;

    public TimetableSlotDAO(DatabaseConnection database) {
        this.database = database;
    }

    // For the administration portal, whose services pass their own Connection
    // to every method so several calls can share one transaction.
    public TimetableSlotDAO() {
        this(null);
    }

    public ArrayList<TimetableSlot> findSlots(Intake intake, ArrayList<Integer> courseIds)
            throws SQLException {
        if (courseIds.isEmpty()) {
            return new ArrayList<>();
        }
        String sql = SELECT_SLOT
                + "JOIN intakes own ON own.intake_id=? "
                + "WHERE i.program_id=own.program_id "
                + "AND i.current_semester<=own.current_semester "
                + "AND lt.course_id IN (" + SqlUtil.placeholders(courseIds.size()) + ")"
                + VALID_SLOT
                + " ORDER BY lt.course_id, (ts.intake_id<>own.intake_id), ts.section_name, "
                + "ts.lab_theory_id, ts.day_of_week, ts.start_time";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setInt(index++, intake.id());
            for (Integer courseId : courseIds) {
                statement.setInt(index++, courseId);
            }
            try (ResultSet result = statement.executeQuery()) {
                return mapAll(result);
            }
        }
    }

    // ----- Administration portal -----

    private static final String ADMIN_SELECT =
            "SELECT ts.slot_id, lt.course_id, c.course_title, c.course_code, ts.lab_theory_id, "
                    + "lt.session_type, lt.duration_minutes, ts.teacher_id, t.teacher_name, "
                    + "i.current_semester AS semester_number, ts.section_name, "
                    + "ts.day_of_week, ts.start_time, ts.end_time, i.intake_id, i.intake_name "
                    + "FROM timetable_slots ts "
                    + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                    + "JOIN courses c ON c.course_id=lt.course_id "
                    + "JOIN teachers t ON t.teacher_id=ts.teacher_id "
                    + "JOIN intakes i ON i.intake_id=ts.intake_id ";

    private static final String ADMIN_ORDER = " ORDER BY FIELD(ts.day_of_week, 'MONDAY', "
            + "'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'), ts.start_time, "
            + "ts.section_name";

    public ArrayList<AdminSlot> findForTeacher(Connection connection, int teacherId)
            throws SQLException {
        return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.teacher_id=?" + ADMIN_ORDER,
                teacherId);
    }

    // section null means every section of the intake.
    public ArrayList<AdminSlot> findForIntake(Connection connection, int intakeId,
                                              String section) throws SQLException {
        if (section == null) {
            return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.intake_id=?" + ADMIN_ORDER,
                    intakeId);
        }
        return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.intake_id=? AND ts.section_name=?"
                + ADMIN_ORDER, intakeId, section);
    }

    public ArrayList<AdminSlot> findForOffering(Connection connection, int intakeId,
                                                String section, int courseId)
            throws SQLException {
        return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.intake_id=? AND ts.section_name=? "
                + "AND lt.course_id=?" + ADMIN_ORDER, intakeId, section, courseId);
    }

    public AdminSlot find(Connection connection, int slotId, boolean lock) throws SQLException {
        ArrayList<AdminSlot> rows = queryAdmin(connection, ADMIN_SELECT + "WHERE ts.slot_id=?"
                + (lock ? " FOR UPDATE OF ts" : ""), slotId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public ArrayList<AdminSlot> findForTeacherOnDay(Connection connection, int teacherId,
                                                    String day) throws SQLException {
        return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.teacher_id=? AND ts.day_of_week=?"
                + ADMIN_ORDER, teacherId, day);
    }

    // Classes on one day that share students with the section: the section
    // itself, and its base section or elective groups ('FA23-BCS-A' and
    // 'FA23-BCS-A G1'). The service decides which of these really clash.
    public ArrayList<AdminSlot> findRelatedSectionsOnDay(Connection connection, int intakeId,
                                                         String baseSection, String day)
            throws SQLException {
        return queryAdmin(connection, ADMIN_SELECT + "WHERE ts.intake_id=? AND ts.day_of_week=? "
                + "AND (ts.section_name=? OR ts.section_name LIKE ?)" + ADMIN_ORDER,
                intakeId, day, baseSection, SqlUtil.likePrefix(baseSection + " "));
    }

    public int countForPart(Connection connection, int intakeId, String section,
                            int labTheoryId, int exceptSlotId) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM timetable_slots "
                + "WHERE intake_id=? AND section_name=? AND lab_theory_id=? AND slot_id<>?",
                intakeId, section, labTheoryId, exceptSlotId);
    }

    public int countForOffering(Connection connection, int intakeId, String section,
                                int courseId) throws SQLException {
        return SqlUtil.queryInt(connection, "SELECT COUNT(*) FROM timetable_slots ts "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                + "WHERE ts.intake_id=? AND ts.section_name=? AND lt.course_id=?",
                intakeId, section, courseId);
    }

    public int insert(Connection connection, int labTheoryId, int teacherId, int intakeId,
                      String section, String day, LocalTime start, LocalTime end)
            throws SQLException {
        return SqlUtil.insertReturningKey(connection, "INSERT INTO timetable_slots "
                + "(lab_theory_id, teacher_id, intake_id, section_name, day_of_week, "
                + "start_time, end_time) VALUES (?,?,?,?,?,?,?)",
                labTheoryId, teacherId, intakeId, section, day, start, end);
    }

    public int update(Connection connection, int slotId, int labTheoryId, int teacherId,
                      int intakeId, String section, String day, LocalTime start, LocalTime end)
            throws SQLException {
        return SqlUtil.update(connection, "UPDATE timetable_slots SET lab_theory_id=?, "
                + "teacher_id=?, intake_id=?, section_name=?, day_of_week=?, start_time=?, "
                + "end_time=? WHERE slot_id=?",
                labTheoryId, teacherId, intakeId, section, day, start, end, slotId);
    }

    public int delete(Connection connection, int slotId) throws SQLException {
        return SqlUtil.update(connection, "DELETE FROM timetable_slots WHERE slot_id=?", slotId);
    }

    // Every class of every intake (for fitting the timetable to the periods).
    public ArrayList<AdminSlot> findAll(Connection connection) throws SQLException {
        return queryAdmin(connection, ADMIN_SELECT + ADMIN_ORDER);
    }

    // Moves a class to a time no real class uses (just after midnight, one
    // second per slot id), so a batch of moves never trips the unique key
    // on (section, part, day, start) halfway through.
    public int park(Connection connection, int slotId) throws SQLException {
        return SqlUtil.update(connection, "UPDATE timetable_slots SET "
                + "start_time=SEC_TO_TIME(slot_id), end_time=SEC_TO_TIME(slot_id + 1) "
                + "WHERE slot_id=?", slotId);
    }

    public int setTime(Connection connection, int slotId, String day, LocalTime start,
                       LocalTime end) throws SQLException {
        return SqlUtil.update(connection, "UPDATE timetable_slots SET day_of_week=?, "
                + "start_time=?, end_time=? WHERE slot_id=?", day, start, end, slotId);
    }

    public int deleteForOffering(Connection connection, int intakeId, String section,
                                 int courseId) throws SQLException {
        return SqlUtil.update(connection, "DELETE ts FROM timetable_slots ts "
                + "JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id "
                + "WHERE ts.intake_id=? AND ts.section_name=? AND lt.course_id=?",
                intakeId, section, courseId);
    }

    public int setTeacherForPart(Connection connection, int intakeId, String section,
                                 int labTheoryId, int teacherId) throws SQLException {
        return SqlUtil.update(connection, "UPDATE timetable_slots SET teacher_id=? "
                + "WHERE intake_id=? AND section_name=? AND lab_theory_id=?",
                teacherId, intakeId, section, labTheoryId);
    }

    private static ArrayList<AdminSlot> queryAdmin(Connection connection, String sql,
                                                   Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            SqlUtil.bind(statement, values);
            try (ResultSet result = statement.executeQuery()) {
                ArrayList<AdminSlot> rows = new ArrayList<>();
                while (result.next()) {
                    rows.add(new AdminSlot(mapSlot(result), result.getInt("intake_id"),
                            result.getString("intake_name"), result.getString("course_code")));
                }
                return rows;
            }
        }
    }

    private static ArrayList<TimetableSlot> mapAll(ResultSet result) throws SQLException {
        ArrayList<TimetableSlot> slots = new ArrayList<>();
        while (result.next()) {
            slots.add(mapSlot(result));
        }
        return slots;
    }

    private static TimetableSlot mapSlot(ResultSet result) throws SQLException {
        return new TimetableSlot(
                result.getInt("slot_id"),
                result.getInt("course_id"),
                result.getString("course_title"),
                result.getInt("lab_theory_id"),
                result.getString("session_type"),
                result.getInt("duration_minutes"),
                result.getInt("teacher_id"),
                result.getString("teacher_name"),
                result.getInt("semester_number"),
                result.getString("section_name"),
                result.getString("day_of_week"),
                result.getTime("start_time").toLocalTime(),
                result.getTime("end_time").toLocalTime());
    }
}
