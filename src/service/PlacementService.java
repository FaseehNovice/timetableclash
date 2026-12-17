package service;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.CourseCatalog;
import model.LabTheory;
import model.PlacementResult;
import model.TeachingDay;
import model.Timetable;
import model.TimetableItem;
import model.TimetableSlot;
import scheduling.ClashAnalyzer;
import scheduling.ConflictDetector;

import java.util.Comparator;

public final class PlacementService {

    public PlacementResult placeCourse(Timetable timetable, CourseCatalog catalog,
                                       TimetableSlot target) {
        String title = catalog.courseTitle(target.courseId());
        ArrayList<TimetableItem> items = timetable.items();
        boolean courseWasPlaced = false;
        boolean sameSection = false;
        for (TimetableItem item : items) {
            if (item.slot().id() == target.id()) {
                return PlacementResult.rejected(timetable,
                        title + " is already scheduled in that slot.");
            }
            if (item.courseId() == target.courseId()) {
                courseWasPlaced = true;
                sameSection |= item.slot().sectionName().equals(target.sectionName());
            }
        }
        if (catalog.labTheory(target.labTheoryId()) == null) {
            return PlacementResult.rejected(timetable,
                    "That slot has no lab/theory part for " + title + ".");
        }
        if (sameSection) {
            return PlacementResult.rejected(timetable, title + " in "
                    + target.sectionName() + " meets at fixed times; drop it on"
                    + " another section's slot to switch sections.");
        }
        return switchSection(timetable, catalog, target, !courseWasPlaced,
                courseWasPlaced ? "Switched " + title + " to " + target.sectionName()
                        : "Added " + title + " (" + target.sectionName() + ")");
    }

    public PlacementResult moveItem(Timetable timetable, CourseCatalog catalog,
                                    TimetableItem source, TimetableSlot target) {
        String title = catalog.courseTitle(source.courseId());
        if (target.courseId() != source.courseId()) {
            return PlacementResult.rejected(timetable, title + " is not offered at that time.");
        }
        if (!timetable.items().contains(source)) {
            return PlacementResult.rejected(timetable,
                    "That class is no longer on the timetable.");
        }
        return placeCourse(timetable, catalog, target);
    }

    public ArrayList<TimetableSlot> availableOptions(Timetable timetable, CourseCatalog catalog,
                                                     HashSet<Integer> selectedCourseIds) {
        ArrayList<TimetableItem> items = timetable.items();
        ArrayList<TimetableSlot> options = new ArrayList<>();
        for (int courseId : selectedCourseIds) {
            HashSet<String> placedSections = new HashSet<>();
            ArrayList<TimetableItem> others = new ArrayList<>();
            for (TimetableItem item : items) {
                if (item.courseId() == courseId) {
                    placedSections.add(item.slot().sectionName());
                } else {
                    others.add(item);
                }
            }
            HashMap<String, ArrayList<TimetableSlot>> sections = sections(catalog, courseId);
            for (String sectionName : sections.keys()) {
                if (placedSections.contains(sectionName)) {
                    continue;
                }
                ArrayList<TimetableSlot> section = sections.get(sectionName);
                if (fitsAround(section, others)) {
                    options.addAll(section);
                }
            }
        }
        options.sort(new Comparator<TimetableSlot>() {
            @Override
            public int compare(TimetableSlot a, TimetableSlot b) {
                int result = Integer.compare(catalog.courseOrder(a.courseId()),
                        catalog.courseOrder(b.courseId()));
                if (result == 0) {
                    result = a.sectionName().compareTo(b.sectionName());
                }
                if (result == 0) {
                    result = b.sessionType().compareTo(a.sessionType());
                }
                if (result == 0) {
                    result = Integer.compare(TeachingDay.indexOf(a.dayOfWeek()),
                            TeachingDay.indexOf(b.dayOfWeek()));
                }
                if (result == 0) {
                    result = a.startTime().compareTo(b.startTime());
                }
                return result;
            }
        });
        return options;
    }

    private static boolean fitsAround(ArrayList<TimetableSlot> section,
                                      ArrayList<TimetableItem> others) {
        for (TimetableSlot slot : section) {
            for (TimetableItem item : others) {
                if (ConflictDetector.overlaps(slot, item.slot())) {
                    return false;
                }
            }
        }
        return true;
    }

    private PlacementResult switchSection(Timetable timetable, CourseCatalog catalog,
                                          TimetableSlot target, boolean courseAdded,
                                          String action) {
        int courseId = target.courseId();
        ArrayList<TimetableItem> items = new ArrayList<>();
        for (TimetableItem item : timetable.items()) {
            if (item.courseId() != courseId) {
                items.add(item);
            }
        }
        ArrayList<TimetableSlot> section = sections(catalog, courseId)
                .getOrDefault(target.sectionName(), ArrayList.of(target));
        ArrayList<TimetableItem> added = new ArrayList<>();
        for (LabTheory labTheory : catalog.labTheoriesFor(courseId)) {
            ArrayList<TimetableSlot> classes = new ArrayList<>();
            for (TimetableSlot slot : section) {
                if (slot.labTheoryId() == labTheory.id()) {
                    classes.add(slot);
                }
            }
            classes.sort(new Comparator<TimetableSlot>() {
                @Override
                public int compare(TimetableSlot a, TimetableSlot b) {
                    boolean aDropped = a.id() == target.id();
                    boolean bDropped = b.id() == target.id();
                    if (aDropped != bDropped) {
                        return aDropped ? -1 : 1;
                    }
                    int result = Integer.compare(TeachingDay.indexOf(a.dayOfWeek()),
                            TeachingDay.indexOf(b.dayOfWeek()));
                    if (result == 0) {
                        result = a.startTime().compareTo(b.startTime());
                    }
                    return result;
                }
            });
            int count = Math.min(labTheory.sessionsPerWeek(), classes.size());
            for (int i = 0; i < count; i++) {
                added.add(new TimetableItem(classes.get(i), i + 1));
            }
        }
        items.addAll(added);

        StringBuilder message = new StringBuilder(action).append(": ");
        for (int i = 0; i < added.size(); i++) {
            TimetableSlot slot = added.get(i).slot();
            message.append(i == 0 ? "" : ", ")
                    .append(shortDay(slot.dayOfWeek())).append(' ')
                    .append(slot.startTime()).append('–').append(slot.endTime());
        }
        message.append('.');
        HashSet<String> clashing = new HashSet<>();
        for (TimetableItem item : added) {
            for (TimetableItem other : ClashAnalyzer.clashesWith(item, items)) {
                if (other.courseId() != courseId) {
                    clashing.add(catalog.courseTitle(other.courseId()));
                }
            }
        }
        if (!clashing.isEmpty()) {
            message.append(" Clashes with ").append(String.join(", ", clashing)).append('.');
        }
        return new PlacementResult(true, new Timetable(items), message.toString(),
                !clashing.isEmpty(), courseAdded);
    }

    private static HashMap<String, ArrayList<TimetableSlot>> sections(CourseCatalog catalog,
                                                                      int courseId) {
        HashMap<String, ArrayList<TimetableSlot>> sections = new HashMap<>();
        for (TimetableSlot slot : catalog.slotsFor(courseId)) {
            ArrayList<TimetableSlot> section = sections.get(slot.sectionName());
            if (section == null) {
                section = new ArrayList<>();
                sections.put(slot.sectionName(), section);
            }
            section.add(slot);
        }
        return sections;
    }

    private static String shortDay(String day) {
        String lower = day.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1, 3);
    }
}
