package service.admin;

import database.CourseDAO;
import database.LabTheoryDAO;
import datastructures.ArrayList;
import model.ClassPeriods;
import model.Course;
import model.CourseSummary;
import model.LabTheory;
import model.TeachingDay;

import java.sql.Connection;
import java.sql.SQLException;

// Courses and their lab/theory requirements.
public final class CourseService {
    // Classes run in the periods from 09:00 to 16:30, so no class may be longer.
    private static final int TEACHING_DAY_MINUTES =
            TeachingDay.minutesBetween(ClassPeriods.FIRST, ClassPeriods.DAY_END);

    private final TransactionRunner runner;
    private final CourseDAO courseDAO = new CourseDAO();
    private final LabTheoryDAO partDAO = new LabTheoryDAO();

    CourseService(TransactionRunner runner) {
        this.runner = runner;
    }

    public ArrayList<CourseSummary> summaries() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<CourseSummary>>() {
            @Override
            public ArrayList<CourseSummary> run(Connection connection) throws SQLException {
                return courseDAO.findAllSummaries(connection);
            }
        });
    }

    public int suggestId() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException {
                return courseDAO.nextId(connection);
            }
        });
    }

    public void create(int id, String codeText, String titleText, int creditHours)
            throws SQLException, ValidationException {
        Course course = validCourse(id, codeText, titleText, creditHours);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (courseDAO.find(connection, id, true) != null) {
                    throw new ValidationException("Course ID " + id + " is already used.");
                }
                checkCode(connection, course);
                courseDAO.insert(connection, course);
                return null;
            }
        });
    }

    public void update(int id, String codeText, String titleText, int creditHours)
            throws SQLException, ValidationException {
        Course course = validCourse(id, codeText, titleText, creditHours);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (courseDAO.find(connection, id, true) == null) {
                    throw new ValidationException("This course no longer exists.");
                }
                checkCode(connection, course);
                courseDAO.update(connection, course);
                return null;
            }
        });
    }

    // Deletes a course that no curriculum or timetable uses, together with
    // its lab/theory parts. Returns the number of parts removed.
    public int delete(int id) throws SQLException, ValidationException {
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                Course course = courseDAO.find(connection, id, true);
                if (course == null) {
                    throw new ValidationException("This course no longer exists.");
                }
                int entries = courseDAO.countCurriculum(connection, id);
                int slots = courseDAO.countSlots(connection, id);
                if (entries > 0 || slots > 0) {
                    throw new ValidationException(course.code() + " is used by " + entries
                            + " curriculum entr" + (entries == 1 ? "y" : "ies") + " and "
                            + slots + " timetable class(es). Remove it from those curricula "
                            + "and timetables first.");
                }
                int parts = partDAO.deleteForCourse(connection, id);
                courseDAO.delete(connection, id);
                return parts;
            }
        });
    }

    public ArrayList<LabTheory> parts(int courseId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<LabTheory>>() {
            @Override
            public ArrayList<LabTheory> run(Connection connection) throws SQLException {
                return partDAO.findForCourse(connection, courseId);
            }
        });
    }

    public int addPart(int courseId, String type, int duration, int perWeek)
            throws SQLException, ValidationException {
        LabTheory part = validPart(0, courseId, type, duration, perWeek);
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                if (courseDAO.find(connection, courseId, true) == null) {
                    throw new ValidationException("This course no longer exists.");
                }
                if (partDAO.typeTaken(connection, courseId, part.sessionType(), 0)) {
                    throw new ValidationException("This course already has a "
                            + label(part) + " part. Edit that one instead.");
                }
                return partDAO.insert(connection, part);
            }
        });
    }

    public void updatePart(int partId, String type, int duration, int perWeek)
            throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                LabTheory old = partDAO.find(connection, partId, true);
                if (old == null) {
                    throw new ValidationException("This session part no longer exists.");
                }
                LabTheory part = validPart(partId, old.courseId(), type, duration, perWeek);
                if (partDAO.typeTaken(connection, old.courseId(), part.sessionType(), partId)) {
                    throw new ValidationException("This course already has a "
                            + label(part) + " part.");
                }
                int slots = partDAO.countSlots(connection, partId);
                if (slots > 0 && part.durationMinutes() != old.durationMinutes()) {
                    throw new ValidationException("The duration cannot change while " + slots
                            + " class(es) of this part are in the timetable: they would no "
                            + "longer match. Remove or reschedule those classes first.");
                }
                int most = partDAO.mostScheduledInOneSection(connection, partId);
                if (part.sessionsPerWeek() < most) {
                    throw new ValidationException("A section already has " + most
                            + " weekly class(es) of this part. Remove some before lowering "
                            + "sessions per week below " + most + ".");
                }
                partDAO.update(connection, part);
                return null;
            }
        });
    }

    public void deletePart(int partId) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                LabTheory part = partDAO.find(connection, partId, true);
                if (part == null) {
                    throw new ValidationException("This session part no longer exists.");
                }
                int slots = partDAO.countSlots(connection, partId);
                int assignments = partDAO.countAssignments(connection, partId);
                if (slots > 0 || assignments > 0) {
                    throw new ValidationException("This " + label(part) + " part has "
                            + assignments + " teacher assignment(s) and " + slots
                            + " timetable class(es). Remove those first.");
                }
                partDAO.delete(connection, partId);
                return null;
            }
        });
    }

    private Course validCourse(int id, String codeText, String titleText, int creditHours)
            throws ValidationException {
        Inputs.positiveId(id, "Course ID");
        String code = Inputs.text(codeText, "Course code", 20).toUpperCase();
        if (code.indexOf(' ') >= 0) {
            throw new ValidationException("Course code cannot contain spaces.");
        }
        String title = Inputs.text(titleText, "Course title", 180);
        if (creditHours <= 0) {
            throw new ValidationException("Credit hours must be positive.");
        }
        Inputs.range(creditHours, 1, 12, "Credit hours");
        return new Course(id, code, title, creditHours, false, 0);
    }

    private void checkCode(Connection connection, Course course)
            throws SQLException, ValidationException {
        if (courseDAO.codeTaken(connection, course.code(), course.id())) {
            throw new ValidationException("Course code " + course.code()
                    + " is already used by another course.");
        }
    }

    private static LabTheory validPart(int id, int courseId, String type, int duration,
                                       int perWeek) throws ValidationException {
        String sessionType = type == null ? "" : type.trim().toUpperCase();
        if (!sessionType.equals("LAB") && !sessionType.equals("THEORY")) {
            throw new ValidationException("Session type must be LAB or THEORY.");
        }
        if (!ClassPeriods.isWhole(duration)) {
            throw new ValidationException("A class fills whole periods of "
                    + ClassPeriods.LENGTH_MINUTES + " minutes, so the duration must be 90, "
                    + "180, 270... minutes (not " + duration + ").");
        }
        if (duration > TEACHING_DAY_MINUTES) {
            throw new ValidationException("Duration cannot be longer than the teaching day ("
                    + TEACHING_DAY_MINUTES + " minutes).");
        }
        if (perWeek <= 0) {
            throw new ValidationException("Sessions per week must be positive.");
        }
        Inputs.range(perWeek, 1, 12, "Sessions per week");
        return new LabTheory(id, courseId, sessionType, duration, perWeek);
    }

    private static String label(LabTheory part) {
        return part.isLab() ? "lab" : "theory";
    }
}
