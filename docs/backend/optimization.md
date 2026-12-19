# How the optimization works (step by step)

This document follows the optimizer through the code: `service/TimetableService.optimize`, `scheduling/TimetableOptimizer`, `ConstraintValidator`, `ConflictDetector`, `ScheduleScorer` and `ClashAnalyzer`. For the short version see [../optimizer-explained.md](../optimizer-explained.md).

## 1. The problem in plain words

A student has picked some courses. Each course has one or two **lab/theory parts** (`LabTheory`), each needing a number of classes a week:

| Course | Part | Classes a week | Length |
|---|---|---|---|
| Data Structures | THEORY | 2 | 90 min |
| Data Structures | LAB | 1 | 180 min |
| Discrete Structures | THEORY | 2 | 90 min |

The university timetable offers many **slots** (`TimetableSlot`) for each part: one per section, per day, per time. The optimizer must choose one slot for every weekly class so that:

1. no two chosen classes overlap (a **clash**);
2. all classes of one course come from **one section**;
3. every slot is valid (right length, within 09:00–20:00, on the half hour, from the student's semester or a lower one);

and, among all timetables that meet those rules, it must return the one with the **lowest penalty score** (fewest days, fewest gaps, earliest hours).

### Vocabulary used in the code

| Term | Meaning |
|---|---|
| `LabTheory` | A part of a course: `sessionType` LAB or THEORY, `durationMinutes`, `sessionsPerWeek` |
| `TimetableSlot` | One real class: lab/theory part, teacher, `sectionName`, `semesterNumber`, day, start, end |
| task | One weekly class to place: `Task(courseId, labTheoryId, occurrence)`. "2 × theory" gives occurrence 1 and 2 |
| candidate slots | Slots of the selected courses the student may attend |
| `TimetableItem` | A placed class: the slot + its occurrence |

## 2. Entry point: `TimetableService.optimize`

```java
public OptimizationResult optimize(CourseCatalog catalog, HashSet<Integer> selectedCourseIds) {
    if (selectedCourseIds.isEmpty()) {
        Timetable empty = Timetable.empty();
        return new OptimizationResult(empty, ScheduleScorer.score(empty.items()), true, null);
    }
    ArrayList<LabTheory> labTheories = …  // parts of the selected courses
    ArrayList<TimetableSlot> candidates = …  // slots of the selected courses
    return new TimetableOptimizer(candidates)
            .optimize(catalog.intake().currentSemester(), labTheories, MAX_SEARCH_NODES);
}
```

- Nothing selected: an empty timetable, no search.
- Otherwise it filters the catalog's lab/theory parts and slots down to the selected courses (plain loops with `HashSet.contains`) and runs the optimizer with a budget of `MAX_SEARCH_NODES = 50_000` steps.
- `MainFrame` calls this on a background thread (`SwingWorker`), so the window never freezes.

## 3. `TimetableOptimizer`

### 3.1 `optimize(studentSemester, labTheories, maxNodes)`

```java
ArrayList<Task> tasks = buildTasks(labTheories);
HashMap<Integer, ArrayList<TimetableSlot>> byLabTheory = …;   // candidate slots per part
Search search = new Search(studentSemester, tasks, byLabTheory, Math.max(100, maxNodes));
search.recurse();
if (search.best != null) {
    return new OptimizationResult(search.best, search.bestMetrics, true, null);
}
ArrayList<TimetableItem> fallback = bestEffort(tasks, byLabTheory);
String problem = "No clash-free timetable exists for this selection; clashing classes are shown in red.";
… + " n class(es) have no slot and could not be placed." when some task got nothing
return new OptimizationResult(new Timetable(fallback), ScheduleScorer.score(fallback), false, problem);
```

1. Build the tasks.
2. Index the candidate slots by lab/theory part, so each task finds its options in O(1).
3. Run the search. If it found any clash-free timetable, return the best one with `clashFree = true`.
4. Otherwise build a best-effort timetable with the greedy fallback and explain the problem.

### 3.2 `buildTasks`

```java
for (LabTheory labTheory : labTheories)
    for (int occurrence = 1; occurrence <= labTheory.sessionsPerWeek(); occurrence++)
        tasks.add(new Task(labTheory.courseId(), labTheory.id(), occurrence));
```

Data Structures (theory 2 + lab 1) gives three tasks: (DS, theory, 1), (DS, theory, 2), (DS, lab, 1).

### 3.3 `bestEffort`: the greedy fallback

Used only when no clash-free timetable exists.

1. Copy the tasks and sort them by how many candidate slots their part has, fewest first (the stable merge sort keeps ties in order).
2. For each task, look at every candidate slot that is not used yet and, if the course already has a section, belongs to that section. Its **cost** is `clashes × 1,000,000 + score`, where `clashes` counts overlaps with classes already placed, and `score` is the `ScheduleScorer` score of the timetable with this slot added.
3. Take the cheapest slot; remember the course's section the first time.

Tasks with no slot at all stay unplaced, and the message says how many.

## 4. The search: `Search`

### 4.1 Fields

| Field | Type | Meaning |
|---|---|---|
| `tasks` | `ArrayList<Task>` | all tasks, numbered 0…n-1 |
| `assigned` | `TimetableSlot[]` | `assigned[i]` = slot chosen for task `i`, or `null` |
| `assignedCount` | `int` | how many tasks are filled |
| `chosen` | `ArrayList<TimetableSlot>` | the filled slots, for overlap tests |
| `usedSlotIds` | `HashSet<Integer>` | slot ids already used |
| `nodesVisited`, `maxNodes`, `budgetReached` | | the search budget |
| `best`, `bestMetrics` | `Timetable`, `ScheduleMetrics` | the best complete timetable so far |

### 4.2 `recurse()`: one step of the search

```java
nodesVisited++;
if (nodesVisited > maxNodes) { budgetReached = true; return; }
if (assignedCount == tasks.size()) { recordComplete(); return; }

// Most constrained first
for each unfilled task i:
    compatible = compatibleFor(i);
    if (compatible.isEmpty()) return;            // dead end
    keep the task with the fewest compatible slots

chosenCompatible.sort(by startTime, then dayOfWeek);   // earlier slots first
for (TimetableSlot slot : chosenCompatible) {
    assigned[chosenTask] = slot; assignedCount++; chosen.add(slot); usedSlotIds.add(slot.id());
    recurse();
    usedSlotIds.remove(slot.id()); chosen.removeLast(); assignedCount--; assigned[chosenTask] = null;
    if (budgetReached) return;
}
```

- **Fail first.** Computing every unfilled task's options at each step costs a little, but it finds dead ends immediately: as soon as one task has no option left, the whole branch is abandoned.
- **Most constrained variable.** Working on the task with the fewest options keeps the search tree narrow.
- **Earlier first.** Sorting the options by start time finds compact, early timetables quickly.
- **Undo exactly what was done** after each recursive call, so the shared structures are back to how they were.

### 4.3 `compatibleFor(taskIndex)`: which slots are still allowed

```java
for every filled task i of the same course:
    section = assigned[i].sectionName();                // the course's section is fixed
    if (same lab/theory part):                          // symmetry breaking
        if (other.occurrence < task.occurrence) lowerId = max(lowerId, assigned[i].id());
        else                                    upperId = min(upperId, assigned[i].id());

for (TimetableSlot slot : byLabTheory.getOrDefault(task.labTheoryId(), NONE)) {
    if (usedSlotIds.contains(slot.id())
            || slot.id() <= lowerId || slot.id() >= upperId
            || (section != null && !section.equals(slot.sectionName()))) continue;
    if (ConstraintValidator.isCompatible(slot, chosen, studentSemester))
        compatible.add(slot);
}
```

- **One section per course:** after the first class of a course is placed, only slots of the same `sectionName` qualify.
- **Symmetry breaking:** theory occurrence 1 and occurrence 2 could swap slots and give the same timetable. Requiring occurrence 1's slot id to be smaller than occurrence 2's means each combination is searched once.

### 4.4 `recordComplete()`

```java
items = one TimetableItem per task (assigned[i], occurrence);
ScheduleMetrics metrics = ScheduleScorer.score(items);
if (bestMetrics == null || metrics.score() < bestMetrics.score()) {
    best = new Timetable(items);
    bestMetrics = metrics;
}
```

Only a strictly lower score replaces the best, so among equal scores the first one found (the earliest) wins.

### 4.5 Is the answer really the best?

Yes, as long as the budget is not reached: the search visits every combination that respects the rules (pruning only branches that cannot be completed, and orderings that are duplicates). The budget is only a safety net against unusually large selections; if it is reached, the best timetable found so far is returned.

## 5. The rules: `ConstraintValidator` and `ConflictDetector`

### 5.1 `ConstraintValidator.isCompatible(slot, chosen, studentSemester)`

```java
if (!isValidSlot(slot, studentSemester)) return false;
for (TimetableSlot existing : chosen)  if (ConflictDetector.overlaps(slot, existing))  return false;
return true;
```

There is no teacher check: every slot is a real class from the published timetable, so its teacher is already scheduled for exactly that time.

### 5.2 `isValidSlot(slot, studentSemester)`

A slot is valid when:

- its semester is not higher than the student's (`semesterNumber <= studentSemester`);
- it starts at or after 09:00 and ends at or before 20:00;
- start is before end, and the length is a positive multiple of 30 minutes;
- the real length (end − start) equals the lab/theory part's `durationMinutes`;
- start and end fall on the hour or half hour.

The SQL already filters most of this; checking again in Java keeps the optimizer correct whatever the data source.

### 5.3 `ConflictDetector`

```java
overlaps(a, b) = same day && a.start < b.end && b.start < a.end
```

- Back-to-back classes (one ends 10:30, the next starts 10:30) do **not** overlap.

## 6. The score: `ScheduleScorer`

```java
score = activeDays      × 10,000
      + idleGapMinutes  ×    100
      + latePenalty     ×     20      // minutes after 15:00 that each class starts
      + earliestOffset  ×      2      // minutes from 09:00 to the first class
      + latestOffset    ×      1      // minutes from 09:00 to the end of the last class
```

How it is computed:

1. Group the classes by day in a `HashMap<String, ArrayList<TimetableSlot>>`; `activeDays` is the number of keys.
2. Sort each day's classes by start time and add up the positive gaps between consecutive classes.
3. While looping, track the earliest start, the latest end and the late penalty.

It returns `ScheduleMetrics(activeDays, idleGapMinutes, earliestStart, latestFinish, score)`; the UI shows the first four in the success message.

### Worked example

FA26, all 5 core courses (13 weekly classes). The best timetable found:

| | Value | × weight | Points |
|---|---|---|---|
| days | 5 | 10,000 | 50,000 |
| gap minutes | 150 | 100 | 15,000 |
| late minutes | 0 | 20 | 0 |
| earliest start 09:00 | 0 | 2 | 0 |
| last end 15:00 | 360 | 1 | 360 |
| **score** | | | **65,360** |

Any 4-day timetable would score at least 40,000 + …, so if one existed without clashes, the search would have preferred it.

## 7. `ClashAnalyzer`: finding clashes after the fact

After a drag-and-drop edit the timetable may contain clashes (the student is allowed to make them). `ClashAnalyzer.findClashes(items)` compares every pair and builds a clash graph, `HashMap<TimetableItem, ArrayList<TimetableItem>>` (see [../DSA.md](../DSA.md#6-the-clash-graph-hashmaptimetableitem-arraylisttimetableitem)). The grid paints its keys red; the course list marks those rows; the summary counts them. `clashesWith(item, items)` lists what one class clashes with, for the message after a drop.

## 8. How fast is it?

Measured on the current data (Windows 10, JDK 25), loading the intake (4 SQL queries) **and** optimizing all its core courses:

| Intake | Semester | Courses offered | Candidate slots | Classes placed | Time |
|---|---|---|---|---|---|
| FA26 | 1 | 6 | 28 | 13 | 67 ms (includes JVM warm-up) |
| SP26 | 2 | 11 | 42 | 13 | 43 ms |
| FA25 | 3 | 16 | 87 | 15 | 36 ms |
| SP25 | 4 | 21 | 132 | 15 | 39 ms |
| FA24 | 5 | 26 | 176 | 8 | 33 ms |
| SP24 | 6 | 32 | 223 | 10 | 30 ms |
| FA23 | 7 | 35 | 252 | 5 | 32 ms |
| SP23 | 8 | 38 | 270 | 0 (no core courses) | 30 ms |

Every result was clash-free, placed every class and kept each course in one section.

## 9. Changing the behavior

| To change | Edit |
|---|---|
| What matters most (days vs gaps vs late classes) | the weights in `ScheduleScorer.score` |
| What counts as "late" | `ScheduleScorer.LATE` (15:00) |
| Teaching hours | `TeachingDay.START` and `END` (also used by the SQL filter) |
| Search budget | `TimetableService.MAX_SEARCH_NODES` |
| Allow mixing sections | remove the `section` check in `compatibleFor` and in `bestEffort` |
