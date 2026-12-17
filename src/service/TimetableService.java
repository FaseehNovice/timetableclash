package service;

import data.TimetableRepository;
import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.Course;
import model.CourseCatalog;
import model.Intake;
import model.LabTheory;
import model.OptimizationResult;
import model.Timetable;
import model.TimetableSlot;
import scheduling.ScheduleScorer;
import scheduling.TimetableOptimizer;

import java.sql.SQLException;
import java.util.Comparator;

public final class TimetableService {
    private static final int MAX_SEARCH_NODES = 50_000;

    private final TimetableRepository repository;

    public TimetableService(TimetableRepository repository) {
        this.repository = repository;
    }

    public String sourceName() {
        return repository.sourceName();
    }

    public ArrayList<Intake> getIntakes() throws SQLException {
        return repository.findIntakes();
    }

    public CourseCatalog loadCatalog(Intake intake) throws SQLException {
        ArrayList<Course> courses = repository.findCourses(intake);
        HashSet<Integer> ownCourseIds = new HashSet<>();
        for (Course course : courses) {
            ownCourseIds.add(course.id());
        }
        for (Course course : repository.findEarlierCourses(intake)) {
            if (!ownCourseIds.contains(course.id())) {
                courses.add(course);
            }
        }
        ArrayList<Integer> courseIds = new ArrayList<>();
        for (Course course : courses) {
            courseIds.add(course.id());
        }
        ArrayList<TimetableSlot> slots =
                withoutDuplicateSections(repository.findSlots(intake, courseIds));

        HashSet<Integer> offered = new HashSet<>();
        for (TimetableSlot slot : slots) {
            offered.add(slot.courseId());
        }
        ArrayList<Course> offeredCourses = new ArrayList<>();
        ArrayList<Integer> offeredIds = new ArrayList<>();
        for (Course course : courses) {
            if (offered.contains(course.id())) {
                offeredCourses.add(course);
                offeredIds.add(course.id());
            }
        }
        ArrayList<LabTheory> labTheories = repository.findLabTheory(offeredIds);
        ArrayList<TimetableSlot> busy =
                withoutCombinedClasses(repository.findBusySlots(intake), slots);
        return new CourseCatalog(intake, offeredCourses, labTheories, slots, busy);
    }

    public OptimizationResult optimize(CourseCatalog catalog, HashSet<Integer> selectedCourseIds) {
        if (selectedCourseIds.isEmpty()) {
            Timetable empty = Timetable.empty();
            return new OptimizationResult(empty, ScheduleScorer.score(empty.items()), true, null);
        }
        ArrayList<LabTheory> labTheories = new ArrayList<>();
        for (LabTheory labTheory : catalog.labTheories()) {
            if (selectedCourseIds.contains(labTheory.courseId())) {
                labTheories.add(labTheory);
            }
        }
        ArrayList<TimetableSlot> candidates = new ArrayList<>();
        for (TimetableSlot slot : catalog.slots()) {
            if (selectedCourseIds.contains(slot.courseId())) {
                candidates.add(slot);
            }
        }
        return new TimetableOptimizer(candidates, catalog.busySlots())
                .optimize(catalog.intake().currentSemester(), labTheories, MAX_SEARCH_NODES);
    }

    static ArrayList<TimetableSlot> withoutDuplicateSections(ArrayList<TimetableSlot> slots) {
        HashMap<String, ArrayList<TimetableSlot>> sections = new HashMap<>();
        for (TimetableSlot slot : slots) {
            String key = slot.courseId() + "#" + slot.sectionName();
            ArrayList<TimetableSlot> section = sections.get(key);
            if (section == null) {
                section = new ArrayList<>();
                sections.put(key, section);
            }
            section.add(slot);
        }
        HashSet<String> seen = new HashSet<>();
        ArrayList<TimetableSlot> kept = new ArrayList<>();
        for (ArrayList<TimetableSlot> section : sections.values()) {
            ArrayList<String> classes = new ArrayList<>();
            for (TimetableSlot slot : section) {
                classes.add(slot.labTheoryId() + "," + slot.dayOfWeek() + ","
                        + slot.startTime() + "," + slot.endTime() + "," + slot.teacherId());
            }
            classes.sort(Comparator.naturalOrder());
            String signature = section.get(0).courseId() + "|" + String.join(";", classes);
            if (seen.add(signature)) {
                kept.addAll(section);
            }
        }
        return kept;
    }

    static ArrayList<TimetableSlot> withoutCombinedClasses(ArrayList<TimetableSlot> busy,
                                                           ArrayList<TimetableSlot> candidates) {
        HashSet<String> shared = new HashSet<>();
        HashSet<Integer> candidateIds = new HashSet<>();
        for (TimetableSlot candidate : candidates) {
            shared.add(teacherTime(candidate));
            candidateIds.add(candidate.id());
        }
        ArrayList<TimetableSlot> kept = new ArrayList<>();
        for (TimetableSlot slot : busy) {
            if (!candidateIds.contains(slot.id()) && !shared.contains(teacherTime(slot))) {
                kept.add(slot);
            }
        }
        return kept;
    }

    private static String teacherTime(TimetableSlot slot) {
        return slot.teacherId() + "," + slot.dayOfWeek() + "," + slot.startTime()
                + "," + slot.endTime();
    }
}
