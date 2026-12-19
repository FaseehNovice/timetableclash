package service.admin;

import database.DashboardDAO;
import datastructures.ArrayList;
import model.CourseOffering;
import model.DashboardStats;
import model.Teacher;

import java.sql.Connection;
import java.sql.SQLException;

public final class DashboardService {
    private final TransactionRunner runner;
    private final DashboardDAO dashboardDAO = new DashboardDAO();

    DashboardService(TransactionRunner runner) {
        this.runner = runner;
    }

    public DashboardStats stats() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<DashboardStats>() {
            @Override
            public DashboardStats run(Connection connection) throws SQLException {
                return dashboardDAO.load(connection, Teacher.PLACEHOLDER_NAME);
            }
        });
    }

    public ArrayList<CourseOffering> withoutTeacher() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<CourseOffering>>() {
            @Override
            public ArrayList<CourseOffering> run(Connection connection) throws SQLException {
                return dashboardDAO.findActiveWithoutTeacher(connection, Teacher.PLACEHOLDER_NAME);
            }
        });
    }

    public ArrayList<CourseOffering> withoutClasses() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<CourseOffering>>() {
            @Override
            public ArrayList<CourseOffering> run(Connection connection) throws SQLException {
                return dashboardDAO.findActiveWithoutSlots(connection);
            }
        });
    }

    // The portal needs the tables of sql/schema.sql; this tells the login screen to say so.
    public boolean schemaReady() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Boolean>() {
            @Override
            public Boolean run(Connection connection) throws SQLException {
                return dashboardDAO.hasAdminTables(connection);
            }
        });
    }
}
