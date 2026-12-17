package scheduling;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.LabTheory;
import model.OptimizationResult;
import model.ScheduleMetrics;
import model.Timetable;
import model.TimetableItem;
import model.TimetableSlot;

import java.util.Comparator;

public final class TimetableOptimizer {
    private static final ArrayList<TimetableSlot> NONE = new ArrayList<>(1);

    private final ArrayList<TimetableSlot> candidates;
    private final ArrayList<TimetableSlot> busySlots;

    public TimetableOptimizer(ArrayList<TimetableSlot> candidates,
                              ArrayList<TimetableSlot> busySlots) {
        this.candidates = candidates.copy();
        this.busySlots = busySlots.copy();
    }

    public OptimizationResult optimize(int studentSemester, ArrayList<LabTheory> labTheories,
                                       int maxNodes) {
        ArrayList<Task> tasks = buildTasks(labTheories);
        HashMap<Integer, ArrayList<TimetableSlot>> byLabTheory = new HashMap<>();
        for (TimetableSlot slot : candidates) {
            ArrayList<TimetableSlot> list = byLabTheory.get(slot.labTheoryId());
            if (list == null) {
                list = new ArrayList<>();
                byLabTheory.put(slot.labTheoryId(), list);
            }
            list.add(slot);
        }

        Search search = new Search(studentSemester, tasks, byLabTheory, Math.max(100, maxNodes));
        search.recurse();
        if (search.best != null) {
            return new OptimizationResult(search.best, search.bestMetrics, true, null);
        }

        ArrayList<TimetableItem> fallback = bestEffort(tasks, byLabTheory);
        String problem = "No clash-free timetable exists for this selection;"
                + " clashing classes are shown in red.";
        int missing = tasks.size() - fallback.size();
        if (missing > 0) {
            problem += " " + missing + " class(es) have no slot and could not be placed.";
        }
        return new OptimizationResult(new Timetable(fallback),
                ScheduleScorer.score(fallback), false, problem);
    }

    private ArrayList<TimetableItem> bestEffort(ArrayList<Task> tasks,
                                                HashMap<Integer, ArrayList<TimetableSlot>> byLabTheory) {
        ArrayList<Task> ordered = tasks.copy();
        ordered.sort(new Comparator<Task>() {
            @Override
            public int compare(Task a, Task b) {
                return Integer.compare(byLabTheory.getOrDefault(a.labTheoryId(), NONE).size(),
                        byLabTheory.getOrDefault(b.labTheoryId(), NONE).size());
            }
        });
        ArrayList<TimetableItem> items = new ArrayList<>();
        HashSet<Integer> used = new HashSet<>();
        HashMap<Integer, String> sectionByCourse = new HashMap<>();
        for (Task task : ordered) {
            TimetableSlot best = null;
            double bestCost = Double.MAX_VALUE;
            String section = sectionByCourse.get(task.courseId());
            for (TimetableSlot slot : byLabTheory.getOrDefault(task.labTheoryId(), NONE)) {
                if (used.contains(slot.id())
                        || (section != null && !section.equals(slot.sectionName()))) {
                    continue;
                }
                int clashes = 0;
                for (TimetableItem item : items) {
                    if (ConflictDetector.overlaps(slot, item.slot())) {
                        clashes++;
                    }
                }
                for (TimetableSlot busy : busySlots) {
                    if (ConflictDetector.teacherClash(slot, busy)) {
                        clashes++;
                    }
                }
                ArrayList<TimetableItem> trial = items.copy();
                trial.add(new TimetableItem(slot, task.occurrence()));
                double cost = clashes * 1_000_000.0 + ScheduleScorer.score(trial).score();
                if (cost < bestCost) {
                    bestCost = cost;
                    best = slot;
                }
            }
            if (best != null) {
                used.add(best.id());
                if (!sectionByCourse.containsKey(task.courseId())) {
                    sectionByCourse.put(task.courseId(), best.sectionName());
                }
                items.add(new TimetableItem(best, task.occurrence()));
            }
        }
        return items;
    }

    private static ArrayList<Task> buildTasks(ArrayList<LabTheory> labTheories) {
        ArrayList<Task> tasks = new ArrayList<>();
        for (LabTheory labTheory : labTheories) {
            for (int occurrence = 1; occurrence <= labTheory.sessionsPerWeek(); occurrence++) {
                tasks.add(new Task(labTheory.courseId(), labTheory.id(), occurrence));
            }
        }
        return tasks;
    }

    private final class Search {
        private final int studentSemester;
        private final ArrayList<Task> tasks;
        private final HashMap<Integer, ArrayList<TimetableSlot>> byLabTheory;
        private final int maxNodes;
        private final TimetableSlot[] assigned;
        private final HashSet<Integer> usedSlotIds = new HashSet<>();
        private final ArrayList<TimetableSlot> chosen = new ArrayList<>();
        private int assignedCount;
        private int nodesVisited;
        private boolean budgetReached;
        private Timetable best;
        private ScheduleMetrics bestMetrics;

        private Search(int studentSemester, ArrayList<Task> tasks,
                       HashMap<Integer, ArrayList<TimetableSlot>> byLabTheory, int maxNodes) {
            this.studentSemester = studentSemester;
            this.tasks = tasks;
            this.byLabTheory = byLabTheory;
            this.maxNodes = maxNodes;
            this.assigned = new TimetableSlot[tasks.size()];
        }

        private void recurse() {
            nodesVisited++;
            if (nodesVisited > maxNodes) {
                budgetReached = true;
                return;
            }
            if (assignedCount == tasks.size()) {
                recordComplete();
                return;
            }

            int chosenTask = -1;
            ArrayList<TimetableSlot> chosenCompatible = null;
            for (int i = 0; i < tasks.size(); i++) {
                if (assigned[i] != null) {
                    continue;
                }
                ArrayList<TimetableSlot> compatible = compatibleFor(i);
                if (compatible.isEmpty()) {
                    return;
                }
                if (chosenCompatible == null || compatible.size() < chosenCompatible.size()) {
                    chosenTask = i;
                    chosenCompatible = compatible;
                }
            }

            chosenCompatible.sort(new Comparator<TimetableSlot>() {
                @Override
                public int compare(TimetableSlot a, TimetableSlot b) {
                    int byStart = a.startTime().compareTo(b.startTime());
                    if (byStart != 0) {
                        return byStart;
                    }
                    return a.dayOfWeek().compareTo(b.dayOfWeek());
                }
            });
            for (TimetableSlot slot : chosenCompatible) {
                assigned[chosenTask] = slot;
                assignedCount++;
                chosen.add(slot);
                usedSlotIds.add(slot.id());
                recurse();
                usedSlotIds.remove(slot.id());
                chosen.removeLast();
                assignedCount--;
                assigned[chosenTask] = null;
                if (budgetReached) {
                    return;
                }
            }
        }

        private ArrayList<TimetableSlot> compatibleFor(int taskIndex) {
            Task task = tasks.get(taskIndex);
            String section = null;
            int lowerId = Integer.MIN_VALUE;
            int upperId = Integer.MAX_VALUE;
            for (int i = 0; i < tasks.size(); i++) {
                Task other = tasks.get(i);
                if (assigned[i] == null || other.courseId() != task.courseId()) {
                    continue;
                }
                section = assigned[i].sectionName();
                if (other.labTheoryId() == task.labTheoryId()) {
                    int id = assigned[i].id();
                    if (other.occurrence() < task.occurrence()) {
                        lowerId = Math.max(lowerId, id);
                    } else {
                        upperId = Math.min(upperId, id);
                    }
                }
            }
            ArrayList<TimetableSlot> compatible = new ArrayList<>();
            for (TimetableSlot slot : byLabTheory.getOrDefault(task.labTheoryId(), NONE)) {
                if (usedSlotIds.contains(slot.id())
                        || slot.id() <= lowerId || slot.id() >= upperId
                        || (section != null && !section.equals(slot.sectionName()))) {
                    continue;
                }
                if (ConstraintValidator.isCompatible(slot, chosen, busySlots, studentSemester)) {
                    compatible.add(slot);
                }
            }
            return compatible;
        }

        private void recordComplete() {
            ArrayList<TimetableItem> items = new ArrayList<>(tasks.size());
            for (int i = 0; i < tasks.size(); i++) {
                items.add(new TimetableItem(assigned[i], tasks.get(i).occurrence()));
            }
            ScheduleMetrics metrics = ScheduleScorer.score(items);
            if (bestMetrics == null || metrics.score() < bestMetrics.score()) {
                best = new Timetable(items);
                bestMetrics = metrics;
            }
        }
    }

    private record Task(int courseId, int labTheoryId, int occurrence) {
    }
}
