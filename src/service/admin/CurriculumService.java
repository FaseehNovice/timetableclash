package service.admin;

import database.CourseDAO;
import database.CurriculumDAO;
import database.IntakeDAO;
import datastructures.ArrayList;
import model.Course;
import model.CurriculumEntry;

import java.sql.Connection;
import java.sql.SQLException;

// Which courses an intake studies in which semester.
public final class CurriculumService {
    private final TransactionRunner runner;
    private final CurriculumDAO curriculumDAO = new CurriculumDAO();
    private final IntakeDAO intakeDAO = new IntakeDAO();
    private final CourseDAO courseDAO = new CourseDAO();

    CurriculumService(TransactionRunner runner) {
        this.runner = runner;
    }

    // semester 0 = every semester.
    public ArrayList<CurriculumEntry> entries(int intakeId, int semester)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<CurriculumEntry>>() {
            @Override
            public ArrayList<CurriculumEntry> run(Connection connection) throws SQLException {
                return curriculumDAO.find(connection, intakeId, semester);
            }
        });
    }

    public ArrayList<Course> coursesOutside(int intakeId)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<Course>>() {
            @Override
            public ArrayList<Course> run(Connection connection) throws SQLException {
                return curriculumDAO.findCoursesOutside(connection, intakeId);
            }
        });
    }

    public void add(int intakeId, int courseId, int semester, boolean compulsory)
            throws SQLException, ValidationException {
        Inputs.range(semester, 1, 8, "Semester");
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (intakeDAO.find(connection, intakeId, true) == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                Course course = courseDAO.find(connection, courseId, false);
                if (course == null) {
                    throw new ValidationException("This course no longer exists.");
                }
                CurriculumEntry existing = curriculumDAO.findEntry(connection, intakeId,
                        courseId, false);
                if (existing != null) {
                    throw new ValidationException(course.code() + " is already in this "
                            + "intake's curriculum (semester " + existing.semester() + ").");
                }
                curriculumDAO.insert(connection, intakeId, courseId, semester, compulsory);
                return null;
            }
        });
    }

    public void update(int intakeId, int courseId, int semester, boolean compulsory)
            throws SQLException, ValidationException {
        Inputs.range(semester, 1, 8, "Semester");
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                CurriculumEntry entry = curriculumDAO.findEntry(connection, intakeId, courseId,
                        true);
                if (entry == null) {
                    throw new ValidationException("This curriculum entry no longer exists.");
                }
                if (entry.semester() != semester && entry.offeringCount() > 0) {
                    throw new ValidationException(entry.course().code() + " is offered in "
                            + "semester " + entry.semester() + " (" + entry.offeringCount()
                            + " section(s)). Withdraw those offerings before moving the "
                            + "course to another semester.");
                }
                curriculumDAO.update(connection, intakeId, courseId, semester, compulsory);
                return null;
            }
        });
    }

    public void remove(int intakeId, int courseId) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                CurriculumEntry entry = curriculumDAO.findEntry(connection, intakeId, courseId,
                        true);
                if (entry == null) {
                    throw new ValidationException("This curriculum entry no longer exists.");
                }
                if (entry.offeringCount() > 0) {
                    throw new ValidationException(entry.course().code() + " is offered to "
                            + entry.offeringCount() + " section(s). Withdraw those offerings "
                            + "first.");
                }
                curriculumDAO.delete(connection, intakeId, courseId);
                return null;
            }
        });
    }
}
