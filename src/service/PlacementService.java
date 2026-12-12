package service;

import model.CourseCatalog;
import model.CourseSessionRequirement;
import model.Offering;
import model.PlacementResult;
import model.ScheduleMetrics;
import model.Timetable;
import model.TimetableItem;
import scheduling.ClashAnalyzer;
import scheduling.ConflictDetector;
import scheduling.ScheduleScorer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies drag-and-drop edits to a timetable. Drops are only allowed on offered slots.
 * A student takes every session of a course from one section (bundle), so dropping a
 * course on a slot switches all of its sessions to that slot's section.
 */
public final class PlacementService {

    /** A course card (or list row) was dropped on one of the course's offered slots. */
    public PlacementResult placeCourse(Timetable timetable, CourseCatalog catalog,
                                       Offering target) {
        String title = catalog.courseTitle(target.courseId());
        if (timetable.items().stream().anyMatch(item -> item.offering().id() == target.id())) {
            return PlacementResult.rejected(timetable,
                    title + " is already scheduled in that slot.");
        }
        if (catalog.requirement(target.requirementId()) == null) {
            return PlacementResult.rejected(timetable,
                    "That slot has no session requirement for " + title + ".");
        }
        boolean courseWasPlaced = timetable.items().stream()
                .anyMatch(item -> item.courseId() == target.courseId());
        boolean sameBundle = timetable.items().stream()
                .anyMatch(item -> item.courseId() == target.courseId()
                        && item.offering().bundleKey().equals(target.bundleKey()));
        if (sameBundle) {
            return PlacementResult.rejected(timetable, title + " in "
                    + target.sectionLabel() + " meets at fixed times; drop it on"
                    + " another section's slot to switch sections.");
        }
        return switchBundle(timetable, catalog, target, !courseWasPlaced,
                courseWasPlaced ? "Switched " + title + " to " + target.sectionLabel()
                        : "Added " + title + " (" + target.sectionLabel() + ")");
    }

    /** A session block already on the timetable was dragged to another offered slot. */
    public PlacementResult moveItem(Timetable timetable, CourseCatalog catalog,
                                    TimetableItem source, Offering target) {
        String title = catalog.courseTitle(source.courseId());
        if (target.courseId() != source.courseId()) {
            return PlacementResult.rejected(timetable,
                    title + " is not offered at that time.");
        }
        if (!timetable.items().contains(source)) {
            return PlacementResult.rejected(timetable,
                    "That session is no longer on the timetable.");
        }
        return placeCourse(timetable, catalog, target);
    }

    /**
     * Sessions of other sections of the selected courses that could replace the
     * chosen section without clashing with any other course: the options the
     * optimizer passed over for a more compact timetable.
     */
    public List<Offering> availableOptions(Timetable timetable, CourseCatalog catalog,
                                           Set<Long> selectedCourseIds) {
        List<TimetableItem> items = timetable.items();
        List<Offering> options = new ArrayList<>();
        for (long courseId : selectedCourseIds) {
            Set<String> placedBundles = new HashSet<>();
            items.stream().filter(item -> item.courseId() == courseId)
                    .forEach(item -> placedBundles.add(item.offering().bundleKey()));
            List<TimetableItem> others = items.stream()
                    .filter(item -> item.courseId() != courseId)
                    .toList();
            for (List<Offering> bundle : bundles(catalog, courseId).values()) {
                if (placedBundles.contains(bundle.get(0).bundleKey())) {
                    continue;
                }
                boolean fits = bundle.stream().allMatch(offering -> others.stream()
                        .noneMatch(item -> ConflictDetector.overlaps(offering, item.offering())));
                if (fits) {
                    options.addAll(bundle);
                }
            }
        }
        options.sort(Comparator
                .comparingInt((Offering offering) ->
                        catalog.courses().indexOf(catalog.course(offering.courseId())))
                .thenComparing(Offering::sectionLabel)
                .thenComparing(Offering::sessionType, Comparator.reverseOrder())
                .thenComparingInt(offering -> dayOrder(offering.dayOfWeek()))
                .thenComparing(Offering::startTime));
        return options;
    }

    private PlacementResult switchBundle(Timetable timetable, CourseCatalog catalog,
                                         Offering target, boolean courseAdded,
                                         String action) {
        long courseId = target.courseId();
        List<TimetableItem> items = new ArrayList<>(timetable.items());
        items.removeIf(item -> item.courseId() == courseId);
        List<Offering> bundle = bundles(catalog, courseId)
                .getOrDefault(target.bundleKey(), List.of(target));
        List<TimetableItem> added = new ArrayList<>();
        for (CourseSessionRequirement requirement : catalog.requirementsFor(courseId)) {
            List<Offering> sessions = bundle.stream()
                    .filter(offering -> offering.requirementId() == requirement.id())
                    .sorted(Comparator.comparing((Offering o) -> o.id() != target.id())
                            .thenComparingInt(o -> dayOrder(o.dayOfWeek()))
                            .thenComparing(Offering::startTime))
                    .limit(requirement.requiredSessions())
                    .toList();
            int occurrence = 1;
            for (Offering offering : sessions) {
                added.add(new TimetableItem(offering, courseId, requirement.id(),
                        occurrence++));
            }
        }
        items.addAll(added);
        ScheduleMetrics metrics = ScheduleScorer.score(items);
        Timetable updated = new Timetable(metrics.score(), items);
        StringBuilder message = new StringBuilder(action).append(": ")
                .append(String.join(", ", added.stream()
                        .map(item -> shortDay(item.offering().dayOfWeek()) + " "
                                + item.offering().startTime() + "–"
                                + item.offering().endTime())
                        .toList()))
                .append('.');
        Set<String> clashing = new LinkedHashSet<>();
        for (TimetableItem item : added) {
            ClashAnalyzer.clashesWith(item, items).stream()
                    .filter(other -> other.courseId() != courseId)
                    .forEach(other -> clashing.add(catalog.courseTitle(other.courseId())));
        }
        if (!clashing.isEmpty()) {
            message.append(" Clashes with ").append(String.join(", ", clashing)).append('.');
        }
        return new PlacementResult(true, updated, message.toString(),
                !clashing.isEmpty(), courseAdded);
    }

    /** The course's offerings grouped by section/group, in repository order. */
    private static Map<String, List<Offering>> bundles(CourseCatalog catalog, long courseId) {
        Map<String, List<Offering>> bundles = new LinkedHashMap<>();
        for (Offering offering : catalog.offeringsFor(courseId)) {
            bundles.computeIfAbsent(offering.bundleKey(), ignored -> new ArrayList<>())
                    .add(offering);
        }
        return bundles;
    }

    private static String shortDay(String day) {
        return capitalize(day).substring(0, 3);
    }

    private static String capitalize(String day) {
        String lower = day.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static int dayOrder(String day) {
        return switch (day.toUpperCase()) {
            case "MONDAY" -> 0;
            case "TUESDAY" -> 1;
            case "WEDNESDAY" -> 2;
            case "THURSDAY" -> 3;
            case "FRIDAY" -> 4;
            case "SATURDAY" -> 5;
            default -> 6;
        };
    }
}
