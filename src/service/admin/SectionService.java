package service.admin;

import database.IntakeDAO;
import database.SectionDAO;
import datastructures.ArrayList;
import datastructures.HashSet;
import model.Intake;
import model.Section;
import model.Teacher;

import java.sql.Connection;
import java.sql.SQLException;

public final class SectionService {
    private static final String PLACEHOLDER = Teacher.PLACEHOLDER_NAME.toUpperCase();

    private final TransactionRunner runner;
    private final SectionDAO sectionDAO = new SectionDAO();
    private final IntakeDAO intakeDAO = new IntakeDAO();

    SectionService(TransactionRunner runner) {
        this.runner = runner;
    }

    public ArrayList<Section> list(int intakeId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<Section>>() {
            @Override
            public ArrayList<Section> run(Connection connection) throws SQLException {
                return sectionDAO.find(connection, intakeId, PLACEHOLDER);
            }
        });
    }

    public Section find(int sectionId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Section>() {
            @Override
            public Section run(Connection connection) throws SQLException {
                return sectionDAO.findOne(connection, sectionId, PLACEHOLDER);
            }
        });
    }

    public ArrayList<Section> withGroups(int sectionId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<Section>>() {
            @Override
            public ArrayList<Section> run(Connection connection)
                    throws SQLException, ValidationException {
                Section section = sectionDAO.findOne(connection, sectionId, PLACEHOLDER);
                if (section == null) {
                    throw new ValidationException("This section no longer exists.");
                }
                return family(connection, section);
            }
        });
    }

    public String suggestName(int intakeId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<String>() {
            @Override
            public String run(Connection connection) throws SQLException {
                Intake intake = intakeDAO.find(connection, intakeId, false);
                ArrayList<String> names = sectionDAO.names(connection, intakeId);
                return nextName(intake == null ? "" : intake.name(), names);
            }
        });
    }

    public int create(int intakeId, String nameText) throws SQLException, ValidationException {
        String name = OfferingService.validSection(nameText);
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                Intake intake = intakeDAO.find(connection, intakeId, true);
                if (intake == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                if (sectionDAO.nameTaken(connection, name, 0)) {
                    throw new ValidationException("A section named " + name
                            + " already exists.");
                }
                requireBase(connection, intakeId, name);
                return sectionDAO.insert(connection, intakeId, name);
            }
        });
    }

    public int rename(int sectionId, String nameText) throws SQLException, ValidationException {
        String name = OfferingService.validSection(nameText);
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                Section section = lockSection(connection, sectionId);
                if (section.name().equals(name)) {
                    return 0;
                }
                boolean caseOnly = section.name().equalsIgnoreCase(name);
                if (!caseOnly && sectionDAO.nameTaken(connection, name, sectionId)) {
                    throw new ValidationException("A section named " + name
                            + " already exists.");
                }
                ArrayList<Section> groups = section.isGroup() ? new ArrayList<>()
                        : sectionDAO.groupsOf(connection, section.intakeId(), section.name(),
                        PLACEHOLDER);
                if (!groups.isEmpty() && !Section.baseOf(name).equals(name)) {
                    throw new ValidationException(section.name() + " has elective groups, so "
                            + "it cannot become a group itself.");
                }
                if (!Section.baseOf(name).equalsIgnoreCase(Section.baseOf(section.name()))) {
                    requireBase(connection, section.intakeId(), name);
                }
                ArrayList<String> groupNames = new ArrayList<>();
                for (Section group : groups) {
                    String renamed = name + group.name().substring(section.name().length());
                    if (renamed.length() > 40) {
                        throw new ValidationException("The group " + group.name()
                                + " would get a name longer than 40 characters.");
                    }
                    if (!caseOnly && sectionDAO.nameTaken(connection, renamed, group.id())) {
                        throw new ValidationException("Renaming would also rename "
                                + group.name() + " to " + renamed + ", which already exists.");
                    }
                    groupNames.add(renamed);
                }
                move(connection, section, name);
                for (int i = 0; i < groups.size(); i++) {
                    move(connection, groups.get(i), groupNames.get(i));
                }
                return 1 + groups.size();
            }
        });
    }

    public int delete(int sectionId, boolean removeContents)
            throws SQLException, ValidationException {
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                Section section = lockSection(connection, sectionId);
                ArrayList<Section> family = family(connection, section);
                int courses = 0;
                int classes = 0;
                for (Section member : family) {
                    courses += member.courses();
                    classes += member.classes();
                }
                if ((courses > 0 || classes > 0) && !removeContents) {
                    throw new ValidationException(section.name()
                            + (family.size() > 1 ? " and its elective groups" : "")
                            + " still " + (family.size() > 1 ? "have " : "has ") + courses
                            + " offered course(s) and " + classes + " timetable class(es).");
                }
                int removed = 0;
                for (int i = family.size() - 1; i >= 0; i--) {
                    Section member = family.get(i);
                    removed += sectionDAO.deleteContents(connection, member.intakeId(),
                            member.name());
                    sectionDAO.delete(connection, member.id());
                }
                return removed;
            }
        });
    }

    private void move(Connection connection, Section section, String name) throws SQLException {
        String from = section.name();
        int fromId = section.id();
        if (from.equalsIgnoreCase(name)) {
            String temporary = "~rename-" + fromId;
            int temporaryId = sectionDAO.insert(connection, section.intakeId(), temporary);
            sectionDAO.moveContents(connection, section.intakeId(), from, temporary);
            sectionDAO.delete(connection, fromId);
            from = temporary;
            fromId = temporaryId;
        }
        sectionDAO.insert(connection, section.intakeId(), name);
        sectionDAO.moveContents(connection, section.intakeId(), from, name);
        sectionDAO.delete(connection, fromId);
    }

    private ArrayList<Section> family(Connection connection, Section section)
            throws SQLException {
        ArrayList<Section> family = new ArrayList<>();
        family.add(section);
        if (!section.isGroup()) {
            family.addAll(sectionDAO.groupsOf(connection, section.intakeId(), section.name(),
                    PLACEHOLDER));
        }
        return family;
    }

    private Section lockSection(Connection connection, int sectionId)
            throws SQLException, ValidationException {
        Section section = sectionDAO.findOne(connection, sectionId, PLACEHOLDER);
        if (section == null) {
            throw new ValidationException("This section no longer exists. Refresh the list.");
        }
        intakeDAO.find(connection, section.intakeId(), true);
        if (!sectionDAO.lock(connection, sectionId)) {
            throw new ValidationException("This section no longer exists. Refresh the list.");
        }
        return sectionDAO.findOne(connection, sectionId, PLACEHOLDER);
    }

    private void requireBase(Connection connection, int intakeId, String name)
            throws SQLException, ValidationException {
        String base = Section.baseOf(name);
        if (base.equals(name)) {
            return;
        }
        if (sectionDAO.intakeOf(connection, base) != intakeId) {
            throw new ValidationException(name + " is an elective group of " + base
                    + ", so create the section " + base + " in this intake first.");
        }
    }

    static String nextName(String intakeName, ArrayList<String> names) {
        HashSet<String> taken = new HashSet<>();
        String stem = null;
        char highest = 0;
        for (String name : names) {
            taken.add(name.toUpperCase());
            if (!Section.baseOf(name).equals(name)) {
                continue;
            }
            int dash = name.lastIndexOf('-');
            if (dash > 0 && dash == name.length() - 2
                    && Character.isLetter(name.charAt(name.length() - 1))) {
                char letter = Character.toUpperCase(name.charAt(name.length() - 1));
                if (stem == null || letter > highest) {
                    stem = name.substring(0, dash + 1);
                    highest = letter;
                }
            }
        }
        if (stem == null) {
            stem = intakeName + "-";
            highest = 'A' - 1;
        }
        for (char letter = (char) (highest + 1); letter <= 'Z'; letter++) {
            String candidate = stem + letter;
            if (!taken.contains(candidate.toUpperCase())) {
                return candidate;
            }
        }
        return stem;
    }
}
