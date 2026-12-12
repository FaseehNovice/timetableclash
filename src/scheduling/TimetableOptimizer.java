package scheduling;

import model.CourseSessionRequirement;
import model.OptimizationResult;
import model.Offering;
import model.ScheduleMetrics;
import model.Section;
import model.Timetable;
import model.TimetableCandidate;
import model.TimetableItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Backtracking search for the most compact clash-free timetable. All sessions of
 * a course come from one bundle (one section and elective group), the way a
 * student registers for a class. Compact means
 * fewest days, smallest gaps and earliest ("left-aligned") slots, as scored by
 * {@link ScheduleScorer}. If no clash-free timetable exists, a greedy
 * best-effort timetable with the fewest clashes is returned instead.
 */
public final class TimetableOptimizer {
    private final List<Offering> candidates;
    private final List<Offering> locked;

    public TimetableOptimizer(List<Offering> candidates, List<Offering> locked) {
        this.candidates = List.copyOf(candidates);
        this.locked = List.copyOf(locked);
    }

    public OptimizationResult optimize(Section section,
                                       List<CourseSessionRequirement> requirements,
                                       int maxCandidates,
                                       int maxNodes) {
        List<Task> tasks = buildTasks(requirements);
        Map<Long, List<Offering>> byRequirement = new HashMap<>();
        for (Offering offering : candidates) {
            byRequirement.computeIfAbsent(offering.requirementId(),
                    ignored -> new ArrayList<>()).add(offering);
        }

        SearchState state = new SearchState(
                section, tasks, byRequirement, Math.max(1, maxCandidates),
                Math.max(100, maxNodes));
        state.recurse();

        List<TimetableCandidate> ranked = new ArrayList<>(state.candidates);
        ranked.sort(Comparator.comparingDouble(
                candidate -> candidate.metrics().score()));
        if (!ranked.isEmpty()) {
            return new OptimizationResult(List.copyOf(ranked), List.of(),
                    state.searchBudgetReached, state.nodesVisited, true);
        }

        TimetableCandidate fallback = bestEffort(tasks, byRequirement);
        List<String> diagnostics = new ArrayList<>();
        diagnostics.add("No clash-free timetable exists for this selection;"
                + " clashing classes are shown in red.");
        int missing = tasks.size() - fallback.timetable().items().size();
        if (missing > 0) {
            diagnostics.add(missing + " session(s) have no offering and could not be placed.");
        }
        return new OptimizationResult(List.of(fallback), List.copyOf(diagnostics),
                state.searchBudgetReached, state.nodesVisited, false);
    }

    private TimetableCandidate bestEffort(List<Task> tasks,
                                          Map<Long, List<Offering>> byRequirement) {
        List<Task> ordered = new ArrayList<>(tasks);
        ordered.sort(Comparator.comparingInt(task ->
                byRequirement.getOrDefault(task.requirementId(), List.of()).size()));
        List<TimetableItem> items = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        Map<Long, String> bundleByCourse = new HashMap<>();
        for (Task task : ordered) {
            Offering best = null;
            double bestCost = Double.MAX_VALUE;
            String bundle = bundleByCourse.get(task.courseId());
            for (Offering offering : byRequirement.getOrDefault(
                    task.requirementId(), List.of())) {
                if (offering.courseId() != task.courseId()
                        || used.contains(offering.id())
                        || (bundle != null && !bundle.equals(offering.bundleKey()))) {
                    continue;
                }
                int clashes = 0;
                for (TimetableItem item : items) {
                    if (ConflictDetector.overlaps(offering, item.offering())) {
                        clashes++;
                    }
                }
                for (Offering allocation : locked) {
                    if (ConflictDetector.conflicts(offering, allocation)) {
                        clashes++;
                    }
                }
                List<TimetableItem> trial = new ArrayList<>(items);
                trial.add(new TimetableItem(offering, task.courseId(),
                        task.requirementId(), task.occurrenceIndex()));
                double cost = clashes * 1_000_000.0
                        + ScheduleScorer.score(trial).score();
                if (cost < bestCost) {
                    bestCost = cost;
                    best = offering;
                }
            }
            if (best != null) {
                used.add(best.id());
                bundleByCourse.putIfAbsent(task.courseId(), best.bundleKey());
                items.add(new TimetableItem(best, task.courseId(),
                        task.requirementId(), task.occurrenceIndex()));
            }
        }
        ScheduleMetrics metrics = ScheduleScorer.score(items);
        return new TimetableCandidate(new Timetable(metrics.score(), items), metrics);
    }

    private List<Task> buildTasks(List<CourseSessionRequirement> requirements) {
        List<Task> tasks = new ArrayList<>();
        for (CourseSessionRequirement requirement : requirements) {
            for (int occurrence = 1;
                 occurrence <= requirement.requiredSessions();
                 occurrence++) {
                tasks.add(new Task(
                        requirement.courseId(),
                        requirement.id(),
                        occurrence));
            }
        }
        return tasks;
    }

    private final class SearchState {
        private final Section section;
        private final List<Task> tasks;
        private final Map<Long, List<Offering>> byRequirement;
        private final int maxCandidates;
        private final int maxNodes;
        private final List<TimetableCandidate> candidates = new ArrayList<>();
        private final Set<String> signatures = new HashSet<>();
        private final Map<Task, Offering> assignment = new HashMap<>();
        private final Set<Long> usedOfferingIds = new HashSet<>();
        private final List<Offering> selected = new ArrayList<>();
        private int nodesVisited;
        private boolean searchBudgetReached;

        private SearchState(Section section, List<Task> tasks,
                            Map<Long, List<Offering>> byRequirement,
                            int maxCandidates, int maxNodes) {
            this.section = section;
            this.tasks = tasks;
            this.byRequirement = byRequirement;
            this.maxCandidates = maxCandidates;
            this.maxNodes = maxNodes;
        }

        private void recurse() {
            nodesVisited++;
            if (nodesVisited > maxNodes) {
                searchBudgetReached = true;
                return;
            }
            if (assignment.size() == tasks.size()) {
                recordCandidate();
                return;
            }

            Task chosen = null;
            List<Offering> chosenCompatible = null;
            int fewest = Integer.MAX_VALUE;
            for (Task task : tasks) {
                if (assignment.containsKey(task)) {
                    continue;
                }
                List<Offering> compatible = compatibleFor(task);
                if (compatible.isEmpty()) {
                    // Dead end: this task can no longer be placed.
                    return;
                }
                if (compatible.size() < fewest) {
                    fewest = compatible.size();
                    chosen = task;
                    chosenCompatible = compatible;
                }
            }

            if (chosen == null) {
                return;
            }
            // Try earlier slots first so good candidates are found quickly.
            chosenCompatible.sort(Comparator
                    .comparing(Offering::startTime)
                    .thenComparing(Offering::dayOfWeek));
            for (Offering offering : chosenCompatible) {
                assignment.put(chosen, offering);
                selected.add(offering);
                usedOfferingIds.add(offering.id());
                recurse();
                usedOfferingIds.remove(offering.id());
                selected.remove(selected.size() - 1);
                assignment.remove(chosen);
                if (searchBudgetReached) {
                    return;
                }
            }
        }

        private List<Offering> compatibleFor(Task task) {
            String bundle = null;
            long lowerId = Long.MIN_VALUE;
            long upperId = Long.MAX_VALUE;
            for (Map.Entry<Task, Offering> entry : assignment.entrySet()) {
                Task other = entry.getKey();
                if (other.courseId() != task.courseId()) {
                    continue;
                }
                bundle = entry.getValue().bundleKey();
                if (other.requirementId() == task.requirementId()) {
                    // Occurrences of one requirement are interchangeable: keep them in
                    // id order so each combination is searched only once.
                    long id = entry.getValue().id();
                    if (other.occurrenceIndex() < task.occurrenceIndex()) {
                        lowerId = Math.max(lowerId, id);
                    } else {
                        upperId = Math.min(upperId, id);
                    }
                }
            }
            List<Offering> compatible = new ArrayList<>();
            for (Offering offering : byRequirement.getOrDefault(
                    task.requirementId(), List.of())) {
                if (offering.courseId() != task.courseId()
                        || usedOfferingIds.contains(offering.id())
                        || offering.id() <= lowerId || offering.id() >= upperId
                        || (bundle != null && !bundle.equals(offering.bundleKey()))) {
                    continue;
                }
                if (ConstraintValidator.isCompatible(
                        offering, selected, locked, section)) {
                    compatible.add(offering);
                }
            }
            return compatible;
        }

        private void recordCandidate() {
            List<TimetableItem> items = new ArrayList<>();
            for (Task task : tasks) {
                Offering offering = assignment.get(task);
                items.add(new TimetableItem(
                        offering, task.courseId(),
                        task.requirementId(), task.occurrenceIndex()));
            }
            String signature = items.stream()
                    .map(item -> item.offering().id())
                    .sorted()
                    .map(String::valueOf)
                    .reduce((left, right) -> left + "," + right)
                    .orElse("");
            if (!signatures.add(signature)) {
                return;
            }
            ScheduleMetrics metrics = ScheduleScorer.score(items);
            Timetable timetable = new Timetable(metrics.score(), items);
            candidates.add(new TimetableCandidate(timetable, metrics));
            candidates.sort(Comparator.comparingDouble(
                    candidate -> candidate.metrics().score()));
            if (candidates.size() > maxCandidates) {
                candidates.remove(candidates.size() - 1);
            }
        }
    }

    private record Task(long courseId, long requirementId, int occurrenceIndex) {
    }
}
