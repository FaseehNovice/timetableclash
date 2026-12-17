package model;

import datastructures.ArrayList;
import datastructures.HashMap;

public final class CourseCatalog {
    private static final ArrayList<LabTheory> NO_LAB_THEORY = new ArrayList<>(1);
    private static final ArrayList<TimetableSlot> NO_SLOTS = new ArrayList<>(1);

    private final Intake intake;
    private final ArrayList<Course> courses;
    private final ArrayList<LabTheory> labTheories;
    private final ArrayList<TimetableSlot> slots;
    private final ArrayList<TimetableSlot> busySlots;

    private final HashMap<Integer, Course> courseById = new HashMap<>();
    private final HashMap<Integer, Integer> courseOrder = new HashMap<>();
    private final HashMap<Integer, LabTheory> labTheoryById = new HashMap<>();
    private final HashMap<Integer, ArrayList<LabTheory>> labTheoryByCourse = new HashMap<>();
    private final HashMap<Integer, ArrayList<TimetableSlot>> slotsByCourse = new HashMap<>();

    public CourseCatalog(Intake intake, ArrayList<Course> courses,
                         ArrayList<LabTheory> labTheories, ArrayList<TimetableSlot> slots,
                         ArrayList<TimetableSlot> busySlots) {
        this.intake = intake;
        this.courses = courses.copy();
        this.labTheories = labTheories.copy();
        this.slots = slots.copy();
        this.busySlots = busySlots.copy();
        for (int i = 0; i < courses.size(); i++) {
            courseById.put(courses.get(i).id(), courses.get(i));
            courseOrder.put(courses.get(i).id(), i);
        }
        for (LabTheory labTheory : labTheories) {
            labTheoryById.put(labTheory.id(), labTheory);
            listFor(labTheoryByCourse, labTheory.courseId()).add(labTheory);
        }
        for (TimetableSlot slot : slots) {
            listFor(slotsByCourse, slot.courseId()).add(slot);
        }
    }

    private static <T> ArrayList<T> listFor(HashMap<Integer, ArrayList<T>> map, int key) {
        ArrayList<T> list = map.get(key);
        if (list == null) {
            list = new ArrayList<>();
            map.put(key, list);
        }
        return list;
    }

    public Intake intake() {
        return intake;
    }

    public ArrayList<Course> courses() {
        return courses.copy();
    }

    public ArrayList<LabTheory> labTheories() {
        return labTheories.copy();
    }

    public ArrayList<TimetableSlot> slots() {
        return slots.copy();
    }

    public ArrayList<TimetableSlot> busySlots() {
        return busySlots.copy();
    }

    public Course course(int courseId) {
        return courseById.get(courseId);
    }

    public int courseOrder(int courseId) {
        return courseOrder.getOrDefault(courseId, Integer.MAX_VALUE);
    }

    public LabTheory labTheory(int labTheoryId) {
        return labTheoryById.get(labTheoryId);
    }

    public ArrayList<LabTheory> labTheoriesFor(int courseId) {
        return labTheoryByCourse.getOrDefault(courseId, NO_LAB_THEORY).copy();
    }

    public ArrayList<TimetableSlot> slotsFor(int courseId) {
        return slotsByCourse.getOrDefault(courseId, NO_SLOTS).copy();
    }

    public String courseTitle(int courseId) {
        Course course = course(courseId);
        return course == null ? "Course " + courseId : course.title();
    }

    public String primaryTeacher(int courseId) {
        HashMap<String, Integer> weights = new HashMap<>();
        for (TimetableSlot slot : slotsByCourse.getOrDefault(courseId, NO_SLOTS)) {
            int weight = slot.isLab() ? 1 : 3;
            weights.put(slot.teacherName(), weights.getOrDefault(slot.teacherName(), 0) + weight);
        }
        String best = "TBA";
        int bestWeight = 0;
        for (String teacher : weights.keys()) {
            if (weights.get(teacher) > bestWeight) {
                best = teacher;
                bestWeight = weights.get(teacher);
            }
        }
        return best;
    }
}
