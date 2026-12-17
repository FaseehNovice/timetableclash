package data;

import database.CourseDAO;
import database.DatabaseConnection;
import database.IntakeDAO;
import database.TimetableSlotDAO;
import datastructures.ArrayList;
import model.Course;
import model.Intake;
import model.LabTheory;
import model.TimetableSlot;

import java.sql.SQLException;

public final class DatabaseRepository implements TimetableRepository {
    private final IntakeDAO intakeDAO;
    private final CourseDAO courseDAO;
    private final TimetableSlotDAO slotDAO;

    public DatabaseRepository(DatabaseConnection connection) {
        intakeDAO = new IntakeDAO(connection);
        courseDAO = new CourseDAO(connection);
        slotDAO = new TimetableSlotDAO(connection);
    }

    @Override
    public String sourceName() {
        return "MySQL database";
    }

    @Override
    public ArrayList<Intake> findIntakes() throws SQLException {
        return intakeDAO.findAll();
    }

    @Override
    public ArrayList<Course> findCourses(Intake intake) throws SQLException {
        return courseDAO.findCourses(intake);
    }

    @Override
    public ArrayList<Course> findEarlierCourses(Intake intake) throws SQLException {
        return courseDAO.findEarlierCourses(intake);
    }

    @Override
    public ArrayList<LabTheory> findLabTheory(ArrayList<Integer> courseIds) throws SQLException {
        return courseDAO.findLabTheory(courseIds);
    }

    @Override
    public ArrayList<TimetableSlot> findSlots(Intake intake, ArrayList<Integer> courseIds)
            throws SQLException {
        return slotDAO.findSlots(intake, courseIds);
    }

    @Override
    public ArrayList<TimetableSlot> findBusySlots(Intake intake) throws SQLException {
        return slotDAO.findBusySlots(intake);
    }
}
