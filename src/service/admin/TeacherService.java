package service.admin;

import database.OfferingDAO;
import database.TeacherDAO;
import database.TimetableSlotDAO;
import datastructures.ArrayList;
import model.AdminSlot;
import model.ClassPeriods;
import model.FreePeriod;
import model.Teacher;
import model.TeacherCourse;
import model.TeacherSummary;
import model.TeachingDay;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalTime;

public final class TeacherService {
    private final TransactionRunner runner;
    private final TeacherDAO teacherDAO = new TeacherDAO();
    private final OfferingDAO offeringDAO = new OfferingDAO();
    private final TimetableSlotDAO slotDAO = new TimetableSlotDAO();
    private final ConflictRules rules = new ConflictRules();

    TeacherService(TransactionRunner runner) {
        this.runner = runner;
    }

    public ArrayList<TeacherSummary> summaries() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<TeacherSummary>>() {
            @Override
            public ArrayList<TeacherSummary> run(Connection connection) throws SQLException {
                return teacherDAO.findAll(connection);
            }
        });
    }

    public ArrayList<Teacher> teachers() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<Teacher>>() {
            @Override
            public ArrayList<Teacher> run(Connection connection) throws SQLException {
                return teacherDAO.findTeachers(connection);
            }
        });
    }

    public int suggestId() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException {
                return teacherDAO.nextId(connection);
            }
        });
    }

    // Adds a teacher under the next free id; returns that id.
    public int create(String nameText) throws SQLException, ValidationException {
        String name = Inputs.text(nameText, "Teacher name", 160);
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                if (teacherDAO.nameTaken(connection, name, 0)) {
                    throw new ValidationException("A teacher named \"" + name
                            + "\" already exists.");
                }
                int id = teacherDAO.nextId(connection);
                teacherDAO.insert(connection, new Teacher(id, name));
                return id;
            }
        });
    }

    public void create(int id, String nameText) throws SQLException, ValidationException {
        Inputs.positiveId(id, "Teacher ID");
        String name = Inputs.text(nameText, "Teacher name", 160);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (teacherDAO.find(connection, id, true) != null) {
                    throw new ValidationException("Teacher ID " + id + " is already used.");
                }
                if (teacherDAO.nameTaken(connection, name, id)) {
                    throw new ValidationException("A teacher named \"" + name
                            + "\" already exists.");
                }
                teacherDAO.insert(connection, new Teacher(id, name));
                return null;
            }
        });
    }

    public void rename(int id, String nameText) throws SQLException, ValidationException {
        String name = Inputs.text(nameText, "Teacher name", 160);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (teacherDAO.find(connection, id, true) == null) {
                    throw new ValidationException("This teacher no longer exists.");
                }
                if (teacherDAO.nameTaken(connection, name, id)) {
                    throw new ValidationException("A teacher named \"" + name
                            + "\" already exists.");
                }
                teacherDAO.update(connection, new Teacher(id, name));
                return null;
            }
        });
    }

    // Refuses while the teacher still has assignments or classes: those have
    // to be reassigned first (reassignAll) or removed in their own screens.
    public void delete(int id) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                Teacher teacher = teacherDAO.find(connection, id, true);
                if (teacher == null) {
                    throw new ValidationException("This teacher no longer exists.");
                }
                int slots = teacherDAO.countSlots(connection, id);
                int assignments = teacherDAO.countAssignments(connection, id);
                if (slots > 0 || assignments > 0) {
                    throw new ValidationException(teacher.name() + " still teaches "
                            + assignments + " course part(s) with " + slots
                            + " weekly class(es). Use \"Reassign\" to hand them to another "
                            + "teacher, or remove them, before deleting.");
                }
                teacherDAO.delete(connection, id);
                return null;
            }
        });
    }

    // Hands every assignment and class of one teacher to another, in one
    // transaction, after checking the new teacher is free at all those times.
    public int reassignAll(int fromId, int toId) throws SQLException, ValidationException {
        if (fromId == toId) {
            throw new ValidationException("Choose a different teacher to reassign to.");
        }
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                // Lock both rows in id order, so two reassignments can never
                // wait for each other.
                teacherDAO.find(connection, Math.min(fromId, toId), true);
                teacherDAO.find(connection, Math.max(fromId, toId), true);
                Teacher from = teacherDAO.find(connection, fromId, false);
                Teacher to = teacherDAO.find(connection, toId, false);
                if (from == null || to == null) {
                    throw new ValidationException("One of the teachers no longer exists.");
                }
                ArrayList<AdminSlot> moving = slotDAO.findForTeacher(connection, fromId);
                ArrayList<Integer> ignore = new ArrayList<>();
                for (AdminSlot slot : moving) {
                    ignore.add(slot.id());
                }
                ArrayList<String> problems = new ArrayList<>();
                for (AdminSlot slot : moving) {
                    problems.addAll(rules.teacherClashes(connection, to,
                            slot.slot().labTheoryId(), slot.slot().sectionName(),
                            slot.slot().dayOfWeek(), slot.slot().startTime(),
                            slot.slot().endTime(), true, ignore));
                }
                if (!problems.isEmpty()) {
                    throw ValidationException.of(limit(problems, 6));
                }
                teacherDAO.reassignAll(connection, fromId, toId);
                return moving.size();
            }
        });
    }

    public ArrayList<TeacherCourse> courses(int teacherId)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<TeacherCourse>>() {
            @Override
            public ArrayList<TeacherCourse> run(Connection connection) throws SQLException {
                return offeringDAO.findForTeacher(connection, teacherId);
            }
        });
    }

    public ArrayList<AdminSlot> timetable(int teacherId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<AdminSlot>>() {
            @Override
            public ArrayList<AdminSlot> run(Connection connection) throws SQLException {
                return slotDAO.findForTeacher(connection, teacherId);
            }
        });
    }

    // The class periods (09:00, 10:30, 12:00, 13:30, 15:00) in which the
    // teacher has no class, one entry per run of free periods per day.
    public static ArrayList<FreePeriod> freePeriods(ArrayList<AdminSlot> classes) {
        ArrayList<FreePeriod> free = new ArrayList<>();
        for (int day = 0; day < TeachingDay.dayCount(); day++) {
            String name = TeachingDay.day(day);
            LocalTime runStart = null;
            for (int period = 0; period < ClassPeriods.COUNT; period++) {
                LocalTime from = ClassPeriods.start(period);
                LocalTime to = ClassPeriods.end(period);
                boolean busy = false;
                for (AdminSlot slot : classes) {
                    busy |= slot.slot().dayOfWeek().equalsIgnoreCase(name)
                            && slot.slot().startTime().isBefore(to)
                            && slot.slot().endTime().isAfter(from);
                }
                if (!busy && runStart == null) {
                    runStart = from;
                }
                if (busy && runStart != null) {
                    free.add(new FreePeriod(name, runStart, from));
                    runStart = null;
                }
            }
            if (runStart != null) {
                free.add(new FreePeriod(name, runStart, ClassPeriods.DAY_END));
            }
        }
        return free;
    }

    static ArrayList<String> limit(ArrayList<String> problems, int max) {
        if (problems.size() <= max) {
            return problems;
        }
        ArrayList<String> shown = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            shown.add(problems.get(i));
        }
        shown.add("… and " + (problems.size() - max) + " more.");
        return shown;
    }
}
