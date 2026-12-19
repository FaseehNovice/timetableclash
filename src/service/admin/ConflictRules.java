package service.admin;

import database.TimetableSlotDAO;
import datastructures.ArrayList;
import model.AdminSlot;
import model.Teacher;
import model.TimetableSlot;
import scheduling.ConflictDetector;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalTime;

// The clash rules every scheduling change is checked against.
//
// Section rule: a section cannot attend two classes at once. A section's
// elective groups ('FA23-BCS-A G1') share students with the section itself
// ('FA23-BCS-A'), so those clash too; two different groups of a section are
// different students and may run in parallel.
//
// Teacher rule: a teacher cannot teach two overlapping classes. The one
// exception is a combined class: the same lab/theory part taught to several
// sections in one room at exactly the same time, which the administrator has
// to allow explicitly. The TBA placeholder teacher is never checked.
final class ConflictRules {
    private final TimetableSlotDAO slotDAO = new TimetableSlotDAO();

    static String baseSection(String section) {
        int space = section.indexOf(' ');
        return space < 0 ? section : section.substring(0, space);
    }

    static boolean shareStudents(String a, String b) {
        if (a.equalsIgnoreCase(b)) {
            return true;
        }
        if (!baseSection(a).equalsIgnoreCase(baseSection(b))) {
            return false;
        }
        return a.indexOf(' ') < 0 || b.indexOf(' ') < 0;
    }

    static boolean overlaps(String day, LocalTime start, LocalTime end, TimetableSlot other) {
        TimetableSlot probe = new TimetableSlot(0, 0, "", 0, "", 0, 0, "", 0, "", day,
                start, end);
        return ConflictDetector.overlaps(probe, other);
    }

    static String describe(AdminSlot slot) {
        TimetableSlot s = slot.slot();
        return slot.courseCode() + " " + (s.isLab() ? "Lab" : "Theory") + " ("
                + s.sectionName() + ", " + dayName(s.dayOfWeek()) + " "
                + s.startTime() + "–" + s.endTime() + ")";
    }

    static String dayName(String day) {
        String lower = day.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    // Classes of the section (or a group sharing its students) that overlap.
    ArrayList<String> sectionClashes(Connection connection, int intakeId, String section,
                                     int labTheoryId, String day, LocalTime start,
                                     LocalTime end, int ignoreSlotId) throws SQLException {
        ArrayList<String> problems = new ArrayList<>();
        for (AdminSlot other : slotDAO.findRelatedSectionsOnDay(connection, intakeId,
                baseSection(section), day)) {
            TimetableSlot s = other.slot();
            if (s.id() == ignoreSlotId || !shareStudents(section, s.sectionName())
                    || !overlaps(day, start, end, s)) {
                continue;
            }
            if (s.labTheoryId() == labTheoryId && s.sectionName().equalsIgnoreCase(section)
                    && s.startTime().equals(start)) {
                problems.add("Duplicate: this class is already in the timetable as "
                        + describe(other) + ".");
            } else {
                problems.add("Section clash: " + section + " already has " + describe(other)
                        + " at that time.");
            }
        }
        return problems;
    }

    // Classes of the teacher that overlap. ignoreSlotIds are the teacher's
    // own classes being moved or replaced.
    ArrayList<String> teacherClashes(Connection connection, Teacher teacher, int labTheoryId,
                                     String section, String day, LocalTime start,
                                     LocalTime end, boolean combined, ArrayList<Integer> ignore)
            throws SQLException {
        ArrayList<String> problems = new ArrayList<>();
        if (teacher.isPlaceholder()) {
            return problems;
        }
        for (AdminSlot other : slotDAO.findForTeacherOnDay(connection, teacher.id(), day)) {
            TimetableSlot s = other.slot();
            if (ignore.contains(s.id()) || !overlaps(day, start, end, s)) {
                continue;
            }
            boolean jointClass = combined && s.labTheoryId() == labTheoryId
                    && !s.sectionName().equalsIgnoreCase(section)
                    && s.startTime().equals(start) && s.endTime().equals(end);
            if (!jointClass) {
                problems.add("Teacher clash: " + teacher.name() + " already teaches "
                        + describe(other) + " at that time.");
            }
        }
        return problems;
    }
}
