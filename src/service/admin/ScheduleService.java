package service.admin;

import database.IntakeDAO;
import database.LabTheoryDAO;
import database.OfferingDAO;
import database.TeacherDAO;
import database.TimetableSlotDAO;
import datastructures.ArrayList;
import model.AdminSlot;
import model.ClassPeriods;
import model.CourseOffering;
import model.Intake;
import model.LabTheory;
import model.SlotRequest;
import model.Teacher;
import model.TeacherAssignment;
import model.TeachingDay;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalTime;

// Timetable slots. Every save is checked here, inside the same transaction
// that writes it, against all scheduling rules; the screens only help the
// administrator pick valid values.
public final class ScheduleService {
    private final TransactionRunner runner;
    private final OfferingDAO offeringDAO = new OfferingDAO();
    private final IntakeDAO intakeDAO = new IntakeDAO();
    private final LabTheoryDAO partDAO = new LabTheoryDAO();
    private final TeacherDAO teacherDAO = new TeacherDAO();
    private final TimetableSlotDAO slotDAO = new TimetableSlotDAO();
    private final ConflictRules rules = new ConflictRules();

    ScheduleService(TransactionRunner runner) {
        this.runner = runner;
    }

    // True when two sections have students in common (a section and its
    // elective groups); screens use it to show the classes that matter.
    public static boolean shareStudents(String a, String b) {
        return ConflictRules.shareStudents(a, b);
    }

    // section null = every section of the intake.
    public ArrayList<AdminSlot> slotsForIntake(int intakeId, String section)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<AdminSlot>>() {
            @Override
            public ArrayList<AdminSlot> run(Connection connection) throws SQLException {
                return slotDAO.findForIntake(connection, intakeId, section);
            }
        });
    }

    public ArrayList<AdminSlot> slotsForOffering(int offeringId)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<AdminSlot>>() {
            @Override
            public ArrayList<AdminSlot> run(Connection connection)
                    throws SQLException, ValidationException {
                CourseOffering offering = offeringDAO.findOne(connection, offeringId, false);
                if (offering == null) {
                    throw new ValidationException("This offering no longer exists.");
                }
                return slotDAO.findForOffering(connection, offering.intakeId(),
                        offering.sectionName(), offering.courseId());
            }
        });
    }

    public ArrayList<AdminSlot> slotsForTeacher(int teacherId)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<AdminSlot>>() {
            @Override
            public ArrayList<AdminSlot> run(Connection connection) throws SQLException {
                return slotDAO.findForTeacher(connection, teacherId);
            }
        });
    }

    // Every rule the request breaks; empty when it can be saved. Changes
    // nothing, so screens can show problems before the administrator saves.
    public ArrayList<String> check(SlotRequest request) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<String>>() {
            @Override
            public ArrayList<String> run(Connection connection) throws SQLException {
                return problems(connection, request, false);
            }
        });
    }

    // Saves a new class (slotId 0) or moves an existing one. Returns its id.
    public int save(SlotRequest request) throws SQLException, ValidationException {
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                ArrayList<String> problems = problems(connection, request, true);
                if (!problems.isEmpty()) {
                    throw ValidationException.of(problems);
                }
                CourseOffering offering = offeringDAO.findOne(connection, request.offeringId(),
                        false);
                if (request.slotId() == 0) {
                    return slotDAO.insert(connection, request.labTheoryId(), request.teacherId(),
                            offering.intakeId(), offering.sectionName(), request.dayOfWeek(),
                            request.startTime(), request.endTime());
                }
                slotDAO.update(connection, request.slotId(), request.labTheoryId(),
                        request.teacherId(), offering.intakeId(), offering.sectionName(),
                        request.dayOfWeek(), request.startTime(), request.endTime());
                return request.slotId();
            }
        });
    }

    public void delete(int slotId) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (slotDAO.find(connection, slotId, true) == null) {
                    throw new ValidationException("This class is no longer in the timetable.");
                }
                slotDAO.delete(connection, slotId);
                return null;
            }
        });
    }

    // lock = true takes row locks in a fixed order (intake, teacher, offering,
    // slot) so two administrators saving at once are checked one after the
    // other and cannot both book the same time.
    private ArrayList<String> problems(Connection connection, SlotRequest request, boolean lock)
            throws SQLException {
        ArrayList<String> problems = new ArrayList<>();
        String day = request.dayOfWeek() == null ? "" : request.dayOfWeek().toUpperCase();
        LocalTime start = request.startTime();
        LocalTime end = request.endTime();
        if (TeachingDay.indexOf(day) < 0) {
            problems.add("Choose a day from Monday to Saturday.");
        }
        if (start == null || end == null) {
            problems.add("Choose a start and an end time.");
            return problems;
        }
        if (!start.isBefore(end)) {
            problems.add("The start time must be before the end time.");
        } else if (!ClassPeriods.isStart(start)) {
            problems.add("Classes start at " + ClassPeriods.startsText() + ".");
        } else if (end.isAfter(ClassPeriods.DAY_END)) {
            problems.add("Classes must end by " + ClassPeriods.DAY_END + "; this one would end at "
                    + end + ".");
        }
        if (!problems.isEmpty()) {
            return problems;
        }

        CourseOffering offering = offeringDAO.findOne(connection, request.offeringId(), false);
        if (offering == null) {
            problems.add("This offering no longer exists. Refresh the list.");
            return problems;
        }
        Intake intake = intakeDAO.find(connection, offering.intakeId(), lock);
        Teacher teacher = teacherDAO.find(connection, request.teacherId(), lock);
        if (lock) {
            offering = offeringDAO.findOne(connection, request.offeringId(), true);
        }
        if (intake == null || offering == null) {
            problems.add("This offering no longer exists. Refresh the list.");
            return problems;
        }
        if (teacher == null) {
            problems.add("Choose an existing teacher.");
            return problems;
        }
        if (request.slotId() != 0 && slotDAO.find(connection, request.slotId(), lock) == null) {
            problems.add("The class being edited is no longer in the timetable.");
            return problems;
        }
        LabTheory part = partDAO.find(connection, request.labTheoryId(), false);
        if (part == null || part.courseId() != offering.courseId()) {
            problems.add("Choose the lab or theory part of " + offering.courseCode() + ".");
            return problems;
        }
        String partName = part.isLab() ? "lab" : "theory";

        TeacherAssignment assignment = offeringDAO.findAssignment(connection, offering.id(),
                part.id());
        if (assignment == null) {
            problems.add("No teacher is assigned to the " + partName + " part of "
                    + offering.label() + ". Assign one under Offerings first.");
        } else if (assignment.teacherId() != teacher.id()) {
            problems.add("Only the assigned teacher, " + assignment.teacherName()
                    + ", may teach the " + partName + " part of " + offering.label() + ".");
        }

        if (!ClassPeriods.isWhole(part.durationMinutes())) {
            problems.add("The " + partName + " part of " + offering.courseCode() + " lasts "
                    + part.durationMinutes() + " minutes, but classes fill whole periods of "
                    + ClassPeriods.LENGTH_MINUTES + " minutes. Change its duration under Courses, "
                    + "or use \"Fit timetable to periods\" on the Dashboard.");
        }
        int minutes = TeachingDay.minutesBetween(start, end);
        if (minutes != part.durationMinutes()) {
            problems.add("A " + partName + " class of " + offering.courseCode() + " lasts "
                    + part.durationMinutes() + " minutes, not " + minutes + ".");
        }

        int scheduled = slotDAO.countForPart(connection, offering.intakeId(),
                offering.sectionName(), part.id(), request.slotId());
        if (scheduled >= part.sessionsPerWeek()) {
            problems.add(offering.sectionName() + " already has " + scheduled + " of "
                    + part.sessionsPerWeek() + " weekly " + partName + " class(es) of "
                    + offering.courseCode() + ".");
        }

        problems.addAll(rules.sectionClashes(connection, offering.intakeId(),
                offering.sectionName(), part.id(), day, start, end, request.slotId()));
        ArrayList<Integer> ignore = new ArrayList<>();
        ignore.add(request.slotId());
        problems.addAll(rules.teacherClashes(connection, teacher, part.id(),
                offering.sectionName(), day, start, end, request.combined(), ignore));
        return problems;
    }
}
