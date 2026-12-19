package service.admin;

import database.CourseDAO;
import database.CurriculumDAO;
import database.IntakeDAO;
import database.LabTheoryDAO;
import database.OfferingDAO;
import database.SectionDAO;
import database.TeacherDAO;
import database.TimetableSlotDAO;
import datastructures.ArrayList;
import datastructures.HashMap;
import model.AdminSlot;
import model.CourseOffering;
import model.CurriculumEntry;
import model.LabTheory;
import model.OfferingRow;
import model.Teacher;
import model.TeacherAssignment;

import java.sql.Connection;
import java.sql.SQLException;

// Course offerings and teacher assignments. A course in the curriculum is not
// offered until an offering is created for a section.
public final class OfferingService {
    private final TransactionRunner runner;
    private final OfferingDAO offeringDAO = new OfferingDAO();
    private final SectionDAO sectionDAO = new SectionDAO();
    private final CurriculumDAO curriculumDAO = new CurriculumDAO();
    private final IntakeDAO intakeDAO = new IntakeDAO();
    private final CourseDAO courseDAO = new CourseDAO();
    private final LabTheoryDAO partDAO = new LabTheoryDAO();
    private final TeacherDAO teacherDAO = new TeacherDAO();
    private final TimetableSlotDAO slotDAO = new TimetableSlotDAO();
    private final ConflictRules rules = new ConflictRules();

    OfferingService(TransactionRunner runner) {
        this.runner = runner;
    }

    // Every curriculum course of the semester: one row per offered section,
    // or one "not offered" row. semester 0 = every semester.
    public ArrayList<OfferingRow> rows(int intakeId, int semester)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<OfferingRow>>() {
            @Override
            public ArrayList<OfferingRow> run(Connection connection) throws SQLException {
                ArrayList<CurriculumEntry> entries =
                        curriculumDAO.find(connection, intakeId, semester);
                ArrayList<CourseOffering> offerings =
                        offeringDAO.find(connection, intakeId, semester);
                ArrayList<TeacherAssignment> assignments =
                        offeringDAO.findAssignments(connection, intakeId, semester);
                HashMap<Integer, Integer> slotCounts =
                        offeringDAO.countSlotsPerOffering(connection, intakeId);
                ArrayList<Integer> courseIds = new ArrayList<>();
                for (CurriculumEntry entry : entries) {
                    courseIds.add(entry.course().id());
                }
                HashMap<Integer, ArrayList<LabTheory>> partsByCourse = new HashMap<>();
                for (LabTheory part : courseDAO.findLabTheory(connection, courseIds)) {
                    listFor(partsByCourse, part.courseId()).add(part);
                }
                ArrayList<OfferingRow> rows = new ArrayList<>();
                for (CurriculumEntry entry : entries) {
                    ArrayList<LabTheory> parts = partsByCourse.getOrDefault(
                            entry.course().id(), new ArrayList<>());
                    boolean any = false;
                    for (CourseOffering offering : offerings) {
                        if (offering.courseId() != entry.course().id()) {
                            continue;
                        }
                        any = true;
                        ArrayList<TeacherAssignment> own = new ArrayList<>();
                        for (TeacherAssignment assignment : assignments) {
                            if (assignment.offeringId() == offering.id()) {
                                own.add(assignment);
                            }
                        }
                        rows.add(new OfferingRow(entry, offering, parts, own,
                                slotCounts.getOrDefault(offering.id(), 0)));
                    }
                    if (!any) {
                        rows.add(new OfferingRow(entry, null, parts, new ArrayList<>(), 0));
                    }
                }
                return rows;
            }
        });
    }

    public ArrayList<CourseOffering> offerings(int intakeId, int semester)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<CourseOffering>>() {
            @Override
            public ArrayList<CourseOffering> run(Connection connection) throws SQLException {
                return offeringDAO.find(connection, intakeId, semester);
            }
        });
    }

    public ArrayList<TeacherAssignment> assignments(int offeringId)
            throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<TeacherAssignment>>() {
            @Override
            public ArrayList<TeacherAssignment> run(Connection connection) throws SQLException {
                return offeringDAO.findAssignmentsOf(connection, offeringId);
            }
        });
    }

    public ArrayList<String> sections(int intakeId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<ArrayList<String>>() {
            @Override
            public ArrayList<String> run(Connection connection) throws SQLException {
                return sectionDAO.names(connection, intakeId);
            }
        });
    }

    public int offer(int intakeId, int courseId, String sectionText)
            throws SQLException, ValidationException {
        String section = validSection(sectionText);
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                if (intakeDAO.find(connection, intakeId, true) == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                CurriculumEntry entry = curriculumDAO.findEntry(connection, intakeId, courseId,
                        false);
                if (entry == null) {
                    throw new ValidationException("Only courses in this intake's curriculum "
                            + "can be offered.");
                }
                if (offeringDAO.exists(connection, intakeId, courseId, section, 0)) {
                    throw new ValidationException(entry.course().code() + " is already "
                            + "offered to " + section + ".");
                }
                ensureSection(connection, intakeId, section);
                return offeringDAO.insert(connection, intakeId, courseId, section);
            }
        });
    }

    // Takes a catalogue course to "ready to schedule" in one transaction:
    // adds it to the intake's curriculum (unless it is already there), offers
    // it to the section (unless it already is) and assigns a teacher to every
    // lab/theory part. Either all of that is saved, or nothing.
    public CourseOffering prepare(int intakeId, int courseId, int semester, boolean compulsory,
                                  String sectionText, int[] labTheoryIds, int[] teacherIds)
            throws SQLException, ValidationException {
        Inputs.range(semester, 1, 8, "Semester");
        String section = validSection(sectionText);
        if (labTheoryIds.length != teacherIds.length) {
            throw new IllegalArgumentException("One teacher per part.");
        }
        for (int teacherId : teacherIds) {
            if (teacherId <= 0) {
                throw new ValidationException("Choose a teacher for every lab/theory part.");
            }
        }
        return runner.write(new TransactionRunner.Work<CourseOffering>() {
            @Override
            public CourseOffering run(Connection connection)
                    throws SQLException, ValidationException {
                // Same lock order as everywhere: intake, teachers, offering.
                if (intakeDAO.find(connection, intakeId, true) == null) {
                    throw new ValidationException("This intake no longer exists.");
                }
                int[] sorted = teacherIds.clone();
                datastructures.ArrayUtil.sort(sorted);
                for (int id : sorted) {
                    if (teacherDAO.find(connection, id, true) == null) {
                        throw new ValidationException("A chosen teacher no longer exists.");
                    }
                }
                model.Course course = courseDAO.find(connection, courseId, false);
                if (course == null) {
                    throw new ValidationException("This course no longer exists.");
                }
                ArrayList<Integer> ids = new ArrayList<>();
                ids.add(courseId);
                ArrayList<LabTheory> parts = courseDAO.findLabTheory(connection, ids);
                if (parts.isEmpty()) {
                    throw new ValidationException(course.code() + " has no lab/theory parts. "
                            + "Add at least one under Courses first.");
                }
                for (LabTheory part : parts) {
                    boolean given = false;
                    for (int id : labTheoryIds) {
                        given |= id == part.id();
                    }
                    if (!given) {
                        throw new ValidationException("Choose a teacher for the "
                                + (part.isLab() ? "lab" : "theory") + " part too.");
                    }
                }
                CurriculumEntry entry = curriculumDAO.findEntry(connection, intakeId, courseId,
                        false);
                if (entry == null) {
                    curriculumDAO.insert(connection, intakeId, courseId, semester, compulsory);
                } else if (entry.semester() != semester) {
                    throw new ValidationException(course.code() + " is already in this "
                            + "intake's curriculum for semester " + entry.semester()
                            + ". Choose semester " + entry.semester() + ", or change it on the "
                            + "Curriculum screen.");
                }
                int offeringId = 0;
                for (CourseOffering existing : offeringDAO.find(connection, intakeId, semester)) {
                    if (existing.courseId() == courseId
                            && existing.sectionName().equalsIgnoreCase(section)) {
                        offeringId = existing.id();
                    }
                }
                if (offeringId == 0) {
                    ensureSection(connection, intakeId, section);
                    offeringId = offeringDAO.insert(connection, intakeId, courseId, section);
                }
                CourseOffering offering = lockOffering(connection, offeringId);
                for (int i = 0; i < labTheoryIds.length; i++) {
                    setAssignment(connection, offering, labTheoryIds[i], teacherIds[i]);
                }
                return offering;
            }
        });
    }

    public void renameSection(int offeringId, String sectionText)
            throws SQLException, ValidationException {
        String section = validSection(sectionText);
        runner.write(new TransactionRunner.Work<Void>() {
            @Override
            public Void run(Connection connection) throws SQLException, ValidationException {
                CourseOffering offering = lockOffering(connection, offeringId);
                if (slotDAO.countForOffering(connection, offering.intakeId(),
                        offering.sectionName(), offering.courseId()) > 0) {
                    throw new ValidationException("This offering already has classes in the "
                            + "timetable, so its section cannot be renamed.");
                }
                if (offeringDAO.exists(connection, offering.intakeId(), offering.courseId(),
                        section, offeringId)) {
                    throw new ValidationException(offering.courseCode() + " is already "
                            + "offered to " + section + ".");
                }
                ensureSection(connection, offering.intakeId(), section);
                offeringDAO.updateSection(connection, offeringId, section);
                return null;
            }
        });
    }

    // Withdraws an offering with its teacher assignments. Its timetable
    // classes are deleted only when removeClasses is true; otherwise an
    // offering with classes is refused. Returns the classes deleted.
    public int withdraw(int offeringId, boolean removeClasses)
            throws SQLException, ValidationException {
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                CourseOffering offering = lockOffering(connection, offeringId);
                int classes = slotDAO.countForOffering(connection, offering.intakeId(),
                        offering.sectionName(), offering.courseId());
                if (classes > 0 && !removeClasses) {
                    throw new ValidationException(offering.label() + " has " + classes
                            + " class(es) in the timetable.");
                }
                int removed = slotDAO.deleteForOffering(connection, offering.intakeId(),
                        offering.sectionName(), offering.courseId());
                offeringDAO.delete(connection, offeringId);
                return removed;
            }
        });
    }

    public int scheduledClasses(int offeringId) throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                CourseOffering offering = offeringDAO.findOne(connection, offeringId, false);
                if (offering == null) {
                    throw new ValidationException("This offering no longer exists.");
                }
                return slotDAO.countForOffering(connection, offering.intakeId(),
                        offering.sectionName(), offering.courseId());
            }
        });
    }

    // Assigns (or changes) the teacher of one part. Classes of that part
    // already in the timetable move to the new teacher, after checking the
    // new teacher is free then. Returns the number of classes moved.
    public int assign(int offeringId, int labTheoryId, int teacherId)
            throws SQLException, ValidationException {
        return saveAssignments(offeringId, new int[] {labTheoryId}, new int[] {teacherId});
    }

    public void unassign(int offeringId, int labTheoryId)
            throws SQLException, ValidationException {
        saveAssignments(offeringId, new int[] {labTheoryId}, new int[] {0});
    }

    // Sets the teacher of several parts in one transaction: all of them are
    // saved, or none. teacherIds[i] = 0 removes that part's assignment.
    // Returns the number of scheduled classes that moved to a new teacher.
    public int saveAssignments(int offeringId, int[] labTheoryIds, int[] teacherIds)
            throws SQLException, ValidationException {
        if (labTheoryIds.length != teacherIds.length) {
            throw new IllegalArgumentException("One teacher per part.");
        }
        return runner.write(new TransactionRunner.Work<Integer>() {
            @Override
            public Integer run(Connection connection) throws SQLException, ValidationException {
                // Same lock order as ScheduleService: intake, teachers, offering.
                CourseOffering unlocked = offeringDAO.findOne(connection, offeringId, false);
                if (unlocked == null) {
                    throw new ValidationException("This offering no longer exists.");
                }
                intakeDAO.find(connection, unlocked.intakeId(), true);
                int[] sorted = teacherIds.clone();
                datastructures.ArrayUtil.sort(sorted);
                for (int id : sorted) {
                    if (id > 0) {
                        teacherDAO.find(connection, id, true);
                    }
                }
                CourseOffering offering = lockOffering(connection, offeringId);
                int moved = 0;
                for (int i = 0; i < labTheoryIds.length; i++) {
                    if (teacherIds[i] == 0) {
                        removeAssignment(connection, offering, labTheoryIds[i]);
                    } else {
                        moved += setAssignment(connection, offering, labTheoryIds[i],
                                teacherIds[i]);
                    }
                }
                return moved;
            }
        });
    }

    private int setAssignment(Connection connection, CourseOffering offering, int labTheoryId,
                              int teacherId) throws SQLException, ValidationException {
        Teacher teacher = teacherDAO.find(connection, teacherId, false);
        if (teacher == null) {
            throw new ValidationException("This teacher no longer exists.");
        }
        LabTheory part = partDAO.find(connection, labTheoryId, false);
        if (part == null || part.courseId() != offering.courseId()) {
            throw new ValidationException("This session part does not belong to "
                    + offering.courseCode() + ".");
        }
        ArrayList<AdminSlot> classes = new ArrayList<>();
        for (AdminSlot slot : slotDAO.findForOffering(connection, offering.intakeId(),
                offering.sectionName(), offering.courseId())) {
            if (slot.slot().labTheoryId() == labTheoryId && slot.slot().teacherId() != teacherId) {
                classes.add(slot);
            }
        }
        ArrayList<Integer> ignore = new ArrayList<>();
        for (AdminSlot slot : classes) {
            ignore.add(slot.id());
        }
        ArrayList<String> problems = new ArrayList<>();
        for (AdminSlot slot : classes) {
            problems.addAll(rules.teacherClashes(connection, teacher, labTheoryId,
                    offering.sectionName(), slot.slot().dayOfWeek(), slot.slot().startTime(),
                    slot.slot().endTime(), true, ignore));
        }
        if (!problems.isEmpty()) {
            problems.addStart("The scheduled " + (part.isLab() ? "lab" : "theory")
                    + " classes cannot move to " + teacher.name() + ":");
            throw ValidationException.of(TeacherService.limit(problems, 6));
        }
        offeringDAO.saveAssignment(connection, offering.id(), offering.courseId(), labTheoryId,
                teacherId);
        slotDAO.setTeacherForPart(connection, offering.intakeId(), offering.sectionName(),
                labTheoryId, teacherId);
        return classes.size();
    }

    private void removeAssignment(Connection connection, CourseOffering offering,
                                  int labTheoryId) throws SQLException, ValidationException {
        int classes = 0;
        for (AdminSlot slot : slotDAO.findForOffering(connection, offering.intakeId(),
                offering.sectionName(), offering.courseId())) {
            if (slot.slot().labTheoryId() == labTheoryId) {
                classes++;
            }
        }
        if (classes > 0) {
            throw new ValidationException("This part has " + classes + " class(es) in the "
                    + "timetable. Remove them, or assign another teacher instead.");
        }
        if (offeringDAO.deleteAssignment(connection, offering.id(), labTheoryId) == 0) {
            throw new ValidationException("This part has no teacher assigned.");
        }
    }

    private CourseOffering lockOffering(Connection connection, int offeringId)
            throws SQLException, ValidationException {
        CourseOffering offering = offeringDAO.findOne(connection, offeringId, true);
        if (offering == null) {
            throw new ValidationException("This offering no longer exists. Refresh the list.");
        }
        return offering;
    }

    // Offering to a section that does not exist yet creates it, as before
    // sections had their own table. A name of another intake is refused.
    private void ensureSection(Connection connection, int intakeId, String section)
            throws SQLException, ValidationException {
        int owner = sectionDAO.intakeOf(connection, section);
        if (owner == 0) {
            String base = model.Section.baseOf(section);
            if (!base.equals(section) && sectionDAO.intakeOf(connection, base) == 0) {
                sectionDAO.insert(connection, intakeId, base);
            } else if (!base.equals(section) && sectionDAO.intakeOf(connection, base) != intakeId) {
                throw new ValidationException(base + " is a section of another intake.");
            }
            sectionDAO.insert(connection, intakeId, section);
        } else if (owner != intakeId) {
            throw new ValidationException(section + " is a section of another intake. "
                    + "Section names must be unique.");
        }
    }

    static String validSection(String text) throws ValidationException {
        String section = Inputs.text(text, "Section", 40);
        if (!section.matches("[A-Za-z0-9][A-Za-z0-9 -]*")) {
            throw new ValidationException("Section may only use letters, digits, spaces and "
                    + "hyphens, e.g. FA24-BCS-A or FA23-BCS-A G1.");
        }
        return section;
    }

    private static <T> ArrayList<T> listFor(HashMap<Integer, ArrayList<T>> map, int key) {
        ArrayList<T> list = map.get(key);
        if (list == null) {
            list = new ArrayList<>();
            map.put(key, list);
        }
        return list;
    }
}
