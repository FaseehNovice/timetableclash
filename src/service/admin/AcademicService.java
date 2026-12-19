package service.admin;

import database.IntakeDAO;
import database.ProgramDAO;
import datastructures.ArrayList;
import model.Intake;
import model.Program;
import model.ProgramSummary;

import java.sql.Connection;
import java.sql.SQLException;

// Degree programs and their intakes.
public final class AcademicService {
    private final TransactionRunner runner;
    private final ProgramDAO programDAO = new ProgramDAO();
    private final IntakeDAO intakeDAO = new IntakeDAO();

    AcademicService(TransactionRunner runner) {
        this.runner = runner;
    }

    public ArrayList<ProgramSummary> programs() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<ProgramSummary>>() {
            @Override
            public ArrayList<ProgramSummary> run(Connection connection) throws SQLException {
                return programDAO.findAll(connection);
            }
        });
    }

    public int suggestProgramId() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException {
                return programDAO.nextId(connection);
            }
        });
    }

    public void createProgram(int id, String nameText) throws SQLException, ValidationException {
        Inputs.positiveId(id, "Program ID");
        String name = Inputs.text(nameText, "Program name", 120);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (programDAO.find(connection, id, true) != null) {
                    throw new ValidationException("Program ID " + id + " is already used.");
                }
                if (programDAO.nameTaken(connection, name, id)) {
                    throw new ValidationException("A program named \"" + name
                            + "\" already exists.");
                }
                programDAO.insert(connection, new Program(id, name));
                return null;
            }
        });
    }

    public void renameProgram(int id, String nameText) throws SQLException, ValidationException {
        String name = Inputs.text(nameText, "Program name", 120);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (programDAO.find(connection, id, true) == null) {
                    throw new ValidationException("This program no longer exists.");
                }
                if (programDAO.nameTaken(connection, name, id)) {
                    throw new ValidationException("A program named \"" + name
                            + "\" already exists.");
                }
                programDAO.update(connection, new Program(id, name));
                return null;
            }
        });
    }

    public void deleteProgram(int id) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                Program program = programDAO.find(connection, id, true);
                if (program == null) {
                    throw new ValidationException("This program no longer exists.");
                }
                int intakes = programDAO.countIntakes(connection, id);
                if (intakes > 0) {
                    throw new ValidationException(program.name() + " still has " + intakes
                            + " intake(s). Delete or move those intakes first.");
                }
                programDAO.delete(connection, id);
                return null;
            }
        });
    }

    public ArrayList<Intake> intakes() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<Intake>>() {
            @Override
            public ArrayList<Intake> run(Connection connection) throws SQLException {
                return intakeDAO.findAll(connection);
            }
        });
    }

    public int suggestIntakeId() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException {
                return intakeDAO.nextId(connection);
            }
        });
    }

    public void saveIntake(boolean isNew, int id, int programId, String nameText, int year,
                           int semester) throws SQLException, ValidationException {
        Inputs.positiveId(id, "Intake ID");
        String name = validIntakeName(nameText, year);
        Inputs.range(semester, 1, 8, "Current semester");
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                if (programDAO.find(connection, programId, true) == null) {
                    throw new ValidationException("Choose an existing program.");
                }
                Intake existing = intakeDAO.find(connection, id, true);
                if (isNew && existing != null) {
                    throw new ValidationException("Intake ID " + id + " is already used.");
                }
                if (!isNew && existing == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                if (intakeDAO.nameTaken(connection, programId, name, id)) {
                    throw new ValidationException("This program already has an intake named "
                            + name + ".");
                }
                if (isNew) {
                    intakeDAO.insert(connection, id, programId, name, year, semester);
                } else {
                    intakeDAO.update(connection, id, programId, name, year, semester);
                }
                return null;
            }
        });
    }

    public void deleteIntake(int id) throws SQLException, ValidationException {
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                Intake intake = intakeDAO.find(connection, id, true);
                if (intake == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                int curriculum = intakeDAO.countCurriculum(connection, id);
                int offerings = intakeDAO.countOfferings(connection, id);
                int slots = intakeDAO.countSlots(connection, id);
                if (curriculum > 0 || offerings > 0 || slots > 0) {
                    throw new ValidationException(intake.name() + " still has " + curriculum
                            + " curriculum course(s), " + offerings + " offering(s) and "
                            + slots + " timetable class(es). Remove those first.");
                }
                // Its sections are empty (no offering, no class), so they go too.
                new database.SectionDAO().deleteEmpty(connection, id);
                intakeDAO.delete(connection, id);
                return null;
            }
        });
    }

    // FA24 = Fall 2024, SP25 = Spring 2025. The optimizer only understands
    // these two seasons, and the digits must match the year.
    private static String validIntakeName(String text, int year) throws ValidationException {
        String name = Inputs.text(text, "Intake name", 10).toUpperCase();
        Inputs.range(year, 2000, 2099, "Intake year");
        if (!name.matches("(FA|SP)\\d{2}")) {
            throw new ValidationException("Intake name must be FA or SP followed by two "
                    + "digits, e.g. FA24 or SP25.");
        }
        if (Integer.parseInt(name.substring(2)) != year % 100) {
            throw new ValidationException("Intake " + name + " does not match the year "
                    + year + ".");
        }
        return name;
    }
}
