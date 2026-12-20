package ai;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.Course;
import model.CourseCatalog;
import model.Intake;
import model.LabTheory;
import model.ScheduleMetrics;
import model.TeachingDay;
import model.Timetable;
import model.TimetableItem;
import model.TimetableSlot;
import scheduling.ScheduleScorer;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;

public final class AdvisorContextBuilder {
    private static final int MAX_LENGTH = 14000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private AdvisorContextBuilder() {
    }

    public static String build(CourseCatalog catalog, Timetable timetable,
                               HashSet<Integer> selected,
                               HashMap<TimetableItem, ArrayList<TimetableItem>> clashes) {
        StringBuilder out = new StringBuilder(4096);
        out.append("STUDENT SNAPSHOT (live data from the student's timetable app; the ONLY")
                .append(" source of truth about courses, sections and times)\n");
        if (catalog == null) {
            out.append("No intake is selected yet, so no courses are loaded.\n");
            return out.toString();
        }
        ArrayList<TimetableItem> items = timetable == null
                ? new ArrayList<>() : timetable.items();
        appendIntake(out, catalog.intake());
        appendCatalog(out, catalog, selected);
        appendSelection(out, catalog, selected);
        appendTimetable(out, catalog, items);
        appendClashes(out, catalog, items, clashes);
        out.append("\nNOT IN THIS SNAPSHOT: prerequisite chains, grades/CGPA, add/drop deadlines,")
                .append(" fees. Do not guess them.\n");
        if (out.length() > MAX_LENGTH) {
            out.setLength(MAX_LENGTH);
            out.append("\n[snapshot shortened]\n");
        }
        return out.toString();
    }

    private static void appendIntake(StringBuilder out, Intake intake) {
        out.append("Program: ").append(intake.programName())
                .append(" | Intake: ").append(intake.name());
        if (intake.season() != null) {
            out.append(" (").append(intake.season()).append(' ').append(intake.year()).append(')');
        }
        out.append(" | Current semester: ").append(intake.currentSemester()).append('\n');
    }

    private static void appendCatalog(StringBuilder out, CourseCatalog catalog,
                                      HashSet<Integer> selected) {
        ArrayList<Course> courses = catalog.courses();
        out.append("\nCOURSE CATALOG (").append(courses.size())
                .append(" courses offered to this intake)\n")
                .append("Format: CODE | Title | credit hours | compulsory/elective | weekly parts")
                .append(" | sections offered | status\n");
        for (Course course : courses) {
            out.append("- ").append(course.code())
                    .append(" | ").append(course.title())
                    .append(" | ").append(course.creditHours()).append(" CH")
                    .append(" | ").append(course.compulsory() ? "compulsory" : "elective")
                    .append(" | ").append(parts(catalog.labTheoriesFor(course.id())))
                    .append(" | ").append(sectionCount(catalog.slotsFor(course.id())))
                    .append(" section(s)")
                    .append(" | ").append(selected.contains(course.id())
                            ? "SELECTED" : "not selected");
            if (course.fromEarlierSemester()) {
                out.append(" | repeat/backlog from semester ").append(course.earlierSemester());
            }
            out.append('\n');
        }
    }

    private static void appendSelection(StringBuilder out, CourseCatalog catalog,
                                        HashSet<Integer> selected) {
        int count = 0;
        int credits = 0;
        int compulsoryCredits = 0;
        int labCourses = 0;
        int labMinutes = 0;
        int theoryMinutes = 0;
        for (Course course : catalog.courses()) {
            if (!selected.contains(course.id())) {
                continue;
            }
            count++;
            credits += course.creditHours();
            if (course.compulsory()) {
                compulsoryCredits += course.creditHours();
            }
            boolean hasLab = false;
            for (LabTheory part : catalog.labTheoriesFor(course.id())) {
                int minutes = part.durationMinutes() * part.sessionsPerWeek();
                if (part.isLab()) {
                    hasLab = true;
                    labMinutes += minutes;
                } else {
                    theoryMinutes += minutes;
                }
            }
            if (hasLab) {
                labCourses++;
            }
        }
        out.append("\nCURRENT SELECTION\n")
                .append(count).append(" course(s), ").append(credits).append(" credit hours (")
                .append(compulsoryCredits).append(" compulsory, ")
                .append(credits - compulsoryCredits).append(" elective)\n")
                .append("Courses with a lab: ").append(labCourses)
                .append(" | weekly lab time: ").append(hours(labMinutes))
                .append(" | weekly theory time: ").append(hours(theoryMinutes)).append('\n');
    }

    private static void appendTimetable(StringBuilder out, CourseCatalog catalog,
                                        ArrayList<TimetableItem> items) {
        out.append("\nWEEKLY TIMETABLE (teaching days Monday-Saturday)\n");
        if (items.isEmpty()) {
            out.append("Empty: no classes placed yet.\n");
            return;
        }
        ArrayList<TimetableItem> sorted = items.copy();
        sorted.sort(new ByDayAndTime());
        HashSet<String> busyDays = new HashSet<>();
        String day = null;
        for (TimetableItem item : sorted) {
            TimetableSlot slot = item.slot();
            String itemDay = dayName(slot.dayOfWeek());
            if (!itemDay.equals(day)) {
                day = itemDay;
                busyDays.add(day);
                out.append(day).append(":\n");
            }
            out.append("  ").append(describe(catalog, slot))
                    .append(" | ").append(slot.teacherName()).append('\n');
        }
        StringBuilder free = new StringBuilder();
        for (int i = 0; i < TeachingDay.dayCount(); i++) {
            String name = dayName(TeachingDay.day(i));
            if (!busyDays.contains(name)) {
                free.append(free.length() == 0 ? "" : ", ").append(name);
            }
        }
        ScheduleMetrics metrics = ScheduleScorer.score(items);
        out.append("Days on campus: ").append(metrics.activeDays())
                .append(" | free days: ").append(free.length() == 0 ? "none" : free)
                .append('\n')
                .append("Idle gaps between classes: ").append(metrics.idleGapMinutes())
                .append(" min per week | earliest start ").append(time(metrics.earliestStart()))
                .append(" | latest finish ").append(time(metrics.latestFinish())).append('\n');
    }

    private static void appendClashes(StringBuilder out, CourseCatalog catalog,
                                      ArrayList<TimetableItem> items,
                                      HashMap<TimetableItem, ArrayList<TimetableItem>> clashes) {
        out.append("\nCLASHES\n");
        if (clashes == null || clashes.isEmpty()) {
            out.append("None: no two classes overlap.\n");
            return;
        }
        HashMap<Integer, Integer> perCourse = new HashMap<>();
        int pairs = 0;
        for (int i = 0; i < items.size(); i++) {
            TimetableItem item = items.get(i);
            ArrayList<TimetableItem> others = clashes.get(item);
            if (others == null) {
                continue;
            }
            for (TimetableItem other : others) {
                if (items.indexOf(other) <= i) {
                    continue;
                }
                pairs++;
                out.append("- ").append(describe(catalog, item.slot()))
                        .append("  OVERLAPS  ").append(describe(catalog, other.slot()))
                        .append('\n');
                count(perCourse, item.courseId());
                count(perCourse, other.courseId());
            }
        }
        out.append(pairs).append(" overlapping pair(s). Clashes per course: ");
        boolean first = true;
        for (Integer courseId : perCourse.keys()) {
            Course course = catalog.course(courseId);
            int otherSections = course == null ? 0
                    : Math.max(0, sectionCount(catalog.slotsFor(courseId)) - 1);
            out.append(first ? "" : "; ")
                    .append(course == null ? "course " + courseId : course.code())
                    .append(" in ").append(perCourse.get(courseId))
                    .append(" (other sections offered: ").append(otherSections).append(')');
            first = false;
        }
        out.append("\nDropping a course removes all of its clashes; switching section (drag a")
                .append(" class in the app) may also fix one.\n");
    }

    private static String describe(CourseCatalog catalog, TimetableSlot slot) {
        Course course = catalog.course(slot.courseId());
        String code = course == null ? slot.courseTitle() : course.code() + " " + course.title();
        return code + ", " + (slot.isLab() ? "Lab" : "Theory") + ", "
                + dayName(slot.dayOfWeek()).substring(0, 3) + " "
                + time(slot.startTime()) + "-" + time(slot.endTime())
                + ", section " + slot.sectionName();
    }

    private static String parts(ArrayList<LabTheory> parts) {
        if (parts.isEmpty()) {
            return "no parts defined";
        }
        StringBuilder text = new StringBuilder();
        for (LabTheory part : parts) {
            if (text.length() > 0) {
                text.append(" + ");
            }
            text.append(part.isLab() ? "Lab " : "Theory ")
                    .append(part.sessionsPerWeek()).append('x')
                    .append(part.durationMinutes()).append("min");
        }
        return text.toString();
    }

    private static int sectionCount(ArrayList<TimetableSlot> slots) {
        HashSet<String> sections = new HashSet<>();
        for (TimetableSlot slot : slots) {
            sections.add(slot.sectionName());
        }
        return sections.size();
    }

    private static void count(HashMap<Integer, Integer> counts, int key) {
        counts.put(key, counts.getOrDefault(key, 0) + 1);
    }

    private static String dayName(String day) {
        if (day == null || day.isEmpty()) {
            return "?";
        }
        String lower = day.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static String time(LocalTime time) {
        return time == null ? "-" : TIME.format(time);
    }

    private static String hours(int minutes) {
        return (minutes / 60) + "h" + (minutes % 60 == 0 ? "" : " " + (minutes % 60) + "min");
    }

    private static final class ByDayAndTime implements Comparator<TimetableItem> {
        @Override
        public int compare(TimetableItem a, TimetableItem b) {
            int day = Integer.compare(TeachingDay.indexOf(a.slot().dayOfWeek()),
                    TeachingDay.indexOf(b.slot().dayOfWeek()));
            return day != 0 ? day : a.slot().startTime().compareTo(b.slot().startTime());
        }
    }
}
