# Backend flow

What the backend does for each thing the user does. The frontend side of the same actions is in [../frontend/flow.md](../frontend/flow.md).

```
startup ─► getIntakes ─► (user picks intake) ─► loadCatalog ─► optimize ─► (edits) ─► PlacementService / history
```

## 0. Startup: `main.Main`

1. `DatabaseConfig.load()` reads the user and password from `database.properties` (line 1 and line 2).
2. `new DatabaseRepository(new DatabaseConnection(config))` creates the three DAOs. No connection is opened yet.
3. `new MainFrame(repository)` creates `TimetableService(repository)`, `PlacementService` and `TimetableEditHistory`.

## 1. Load the intakes

`TimetableService.getIntakes()` → `IntakeDAO.findAll()`: one query, returns `ArrayList<Intake>` (newest year first). The UI turns it into the Session (Fall/Spring, from `Intake.season()`) and Intake year boxes.

## 2. Load one intake's catalog: `TimetableService.loadCatalog(intake)`

| Step | Code | Result |
|---|---|---|
| 1 | `repository.findCourses(intake)` | courses of the current semester (`curriculum`) |
| 2 | `repository.findEarlierCourses(intake)` | courses taught to lower semesters; those not already in step 1 are added, tagged with their semester |
| 3 | `repository.findSlots(intake, courseIds)` | every slot of those courses the student may join, own intake first |
| 4 | `withoutDuplicateSections(...)` | drops sections whose classes are identical to an earlier one |
| 5 | keep only courses that still have a slot | `offeredCourses` |
| 6 | `repository.findLabTheory(offeredIds)` | the lab/theory parts |
| 7 | `new CourseCatalog(intake, offeredCourses, labTheories, slots)` | builds the id indexes |

### Step 4: `withoutDuplicateSections`

Sections often attend one combined class: same lab/theory part, day, time and teacher. For the student, choosing section A or B of such a class makes no difference, so only the first copy (the student's own intake, thanks to the SQL order) is kept. It groups slots by course + section name in a `HashMap`, builds a sorted "signature" of each section's classes, and keeps a section only if `seen.add(signature)` is true.

## 3. Optimize: `TimetableService.optimize(catalog, selectedIds)`

1. Nothing selected → an empty timetable.
2. Filter the catalog's lab/theory parts and slots to the selected courses.
3. `new TimetableOptimizer(candidates).optimize(currentSemester, labTheories, 50_000)`.
4. Returns `OptimizationResult(timetable, metrics, clashFree, problem)`.

Details in [optimization.md](optimization.md).

## 4. Drag-and-drop edits: `PlacementService`

### `placeCourse(timetable, catalog, target)`: a course was dropped on one of its slots

Rejected (timetable unchanged, with a message) when:

- the target slot is already in the timetable;
- the slot's lab/theory part is unknown;
- the course is already in the timetable **in the same section** (its times are fixed; drop on another section's slot to switch).

Otherwise `switchSection`:

1. Remove all of the course's classes from the timetable.
2. Take the target's section (all slots of the course with the same `sectionName`).
3. For each lab/theory part, take `sessionsPerWeek` of that section's slots: the dropped slot first, then the rest in week order.
4. Build the message ("Added …" or "Switched … to FA24-BCS-B: Mon 09:00–10:30, …") and list any courses the new classes clash with.
5. Return `PlacementResult(success, newTimetable, message, clash, courseAdded)`.

### `moveItem(timetable, catalog, source, target)`: a class block was dragged

Rejected if the target belongs to another course or the source class is no longer in the timetable; otherwise the same as `placeCourse`.

### `availableOptions(timetable, catalog, selectedIds)`: the "Other Option" rows

For each selected course: group its slots by section; skip sections already in use; keep a section if **none** of its classes overlaps the classes of the *other* courses. The result is sorted by course order, section, theory before lab, day and time.

## 5. Undo / redo: `TimetableEditHistory`

`MainFrame` records an `EditSnapshot(timetable, selectedIds)` after every change:

| Event | Call |
|---|---|
| New intake loaded (first optimize) | `reset(snapshot)` |
| Optimize, drop, delete, Reset | `push(snapshot)` |
| Undo / Redo | `undo()` / `redo()` return the snapshot to show |

It is built on two `Stack`s; see [../DSA.md](../DSA.md#5-stackt-undo-and-redo).
