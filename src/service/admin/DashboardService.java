package service.admin;

import database.DashboardDAO;
import datastructures.ArrayList;
import model.CourseOffering;
import model.DashboardStats;
import model.Teacher;

import java.sql.SQLException;

public final class DashboardService {
    private final TransactionRunner runner;
    private final DashboardDAO dashboardDAO = new DashboardDAO();

    DashboardService(TransactionRunner runner) {
        this.runner = runner;
    }

    public DashboardStats stats() throws SQLException, ValidationException {
        return runner.read(connection -> dashboardDAO.load(connection, Teacher.PLACEHOLDER_NAME));
    }

    public ArrayList<CourseOffering> withoutTeacher() throws SQLException, ValidationException {
        return runner.read(connection -> dashboardDAO.findActiveWithoutTeacher(connection, Teacher.PLACEHOLDER_NAME));
    }

    public ArrayList<CourseOffering> withoutClasses() throws SQLException, ValidationException {
        return runner.read(dashboardDAO::findActiveWithoutSlots);
    }

    public boolean schemaReady() throws SQLException, ValidationException {
        return runner.read(dashboardDAO::hasAdminTables);
    }
}
