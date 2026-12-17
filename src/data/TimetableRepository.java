package data;

import datastructures.ArrayList;
import model.Course;
import model.Intake;
import model.LabTheory;
import model.TimetableSlot;

import java.sql.SQLException;

public interface TimetableRepository {
    String sourceName();

    ArrayList<Intake> findIntakes() throws SQLException;

    ArrayList<Course> findCourses(Intake intake) throws SQLException;

    ArrayList<Course> findEarlierCourses(Intake intake) throws SQLException;

    ArrayList<LabTheory> findLabTheory(ArrayList<Integer> courseIds) throws SQLException;

    ArrayList<TimetableSlot> findSlots(Intake intake, ArrayList<Integer> courseIds)
            throws SQLException;

    ArrayList<TimetableSlot> findBusySlots(Intake intake) throws SQLException;
}
