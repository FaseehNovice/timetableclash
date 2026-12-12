package service;

import data.TimetableRepository;
import model.AcademicScheme;
import model.Course;
import model.CourseCatalog;
import model.CourseSessionRequirement;
import model.Offering;
import model.OptimizationResult;
import model.Section;
import model.Timetable;
import model.TimetableCandidate;
import scheduling.ScheduleScorer;
import scheduling.TimetableOptimizer;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Loads course catalogs and produces optimal timetables. */
public final class TimetableService {
    private static final int MAX_CANDIDATES = 5;
    private static final int MAX_SEARCH_NODES = 50_000;

    private final TimetableRepository repository;

    public TimetableService(TimetableRepository repository) {
        this.repository = repository;
    }

    public String sourceName() {
        return repository.sourceName();
    }

    public List<AcademicScheme> getAllSchemes() throws SQLException {
        return repository.findAllSchemes();
    }

    /** Loads the courses of a scheme that have at least one offering. */
    public CourseCatalog loadCatalog(AcademicScheme scheme) throws SQLException {
        Section section = repository.findDefaultSection(scheme.id());
        if (section == null) {
            throw new SQLException("No active section exists for "
                    + scheme.admissionBatch() + ".");
        }
        List<Course> courses = new ArrayList<>(
                repository.findCourses(scheme.id(), section.semesterId()));
        // Courses of earlier semesters can be taken too (repeats and catch-ups).
        Set<Long> ownCourseIds = courses.stream().map(Course::id).collect(Collectors.toSet());
        repository.findEarlierCourses(section.id()).stream()
                .filter(course -> !ownCourseIds.contains(course.id()))
                .forEach(courses::add);
        List<Long> courseIds = courses.stream().map(Course::id).toList();
        List<Offering> offerings = courseIds.isEmpty() ? List.of()
                : withoutDuplicateBundles(repository.findCandidateOfferings(
                        section.id(), scheme.id(), courseIds));
        Set<Long> offered = offerings.stream()
                .map(Offering::courseId)
                .collect(Collectors.toSet());
        List<Course> offeredCourses = courses.stream()
                .filter(course -> offered.contains(course.id()))
                .toList();
        List<CourseSessionRequirement> requirements = repository.findRequirements(
                offeredCourses.stream().map(Course::id).toList());
        List<Offering> locked = withoutCombinedClasses(
                repository.findExistingAllocations(section.id()), offerings);
        return new CourseCatalog(scheme, section, offeredCourses, requirements,
                offerings, locked);
    }

    public OptimizationResult optimize(CourseCatalog catalog,
                                       Collection<Long> selectedCourseIds) {
        Set<Long> selected = new HashSet<>(selectedCourseIds);
        if (selected.isEmpty()) {
            Timetable empty = new Timetable(0, List.of());
            return new OptimizationResult(
                    List.of(new TimetableCandidate(empty, ScheduleScorer.score(List.of()))),
                    List.of(), false, 0, true);
        }
        List<CourseSessionRequirement> requirements = catalog.requirements().stream()
                .filter(requirement -> selected.contains(requirement.courseId()))
                .toList();
        List<Offering> candidates = catalog.offerings().stream()
                .filter(offering -> selected.contains(offering.courseId()))
                .toList();
        return new TimetableOptimizer(candidates, catalog.lockedAllocations())
                .optimize(catalog.section(), requirements,
                        MAX_CANDIDATES, MAX_SEARCH_NODES);
    }

    /**
     * Sections often share a combined class (same teacher, room and time). Such a
     * bundle offers the student nothing new, so only the first one (the student's
     * own section, as the repository orders them) is kept.
     */
    static List<Offering> withoutDuplicateBundles(List<Offering> offerings) {
        Map<String, List<Offering>> bundles = new LinkedHashMap<>();
        for (Offering offering : offerings) {
            bundles.computeIfAbsent(offering.courseId() + "#" + offering.bundleKey(),
                    ignored -> new ArrayList<>()).add(offering);
        }
        Set<String> seen = new HashSet<>();
        List<Offering> kept = new ArrayList<>();
        for (List<Offering> bundle : bundles.values()) {
            String signature = bundle.get(0).courseId() + "|" + bundle.stream()
                    .map(o -> o.requirementId() + "," + o.dayOfWeek() + ","
                            + o.startTime() + "," + o.endTime() + ","
                            + o.teacherId() + "," + o.roomId())
                    .sorted()
                    .collect(Collectors.joining(";"));
            if (seen.add(signature)) {
                kept.addAll(bundle);
            }
        }
        return kept;
    }

    /**
     * Other semesters' classes block a teacher or room, except when they are the very
     * same combined class as one of the candidates.
     */
    static List<Offering> withoutCombinedClasses(List<Offering> locked,
                                                  List<Offering> candidates) {
        Set<String> shared = new HashSet<>();
        for (Offering candidate : candidates) {
            String time = candidate.dayOfWeek() + "," + candidate.startTime()
                    + "," + candidate.endTime();
            shared.add("T" + candidate.teacherId() + "," + time);
            shared.add("R" + candidate.roomId() + "," + time);
        }
        Set<Long> candidateIds = candidates.stream().map(Offering::id)
                .collect(Collectors.toSet());
        return locked.stream().filter(allocation -> {
            if (candidateIds.contains(allocation.id())) {
                return false;
            }
            String time = allocation.dayOfWeek() + "," + allocation.startTime()
                    + "," + allocation.endTime();
            return !shared.contains("T" + allocation.teacherId() + "," + time)
                    && !shared.contains("R" + allocation.roomId() + "," + time);
        }).toList();
    }
}
