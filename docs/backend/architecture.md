# Backend architecture

The backend is everything that is not Swing: reading MySQL, building the course catalog, the optimizer, drag-and-drop rules and undo/redo. It runs in the same Java process as the window; there is no server.

## Layers

```
            ui (MainFrame)                              ← frontend
                 │ calls
                 ▼
 ┌───────────── service ─────────────┐
 │ TimetableService                  │  load catalogs, optimize
 │ PlacementService                  │  drag-and-drop edits, other options
 │ TimetableEditHistory              │  undo/redo (two stacks)
 └──────┬──────────────────┬─────────┘
        │                  │
        ▼                  ▼
   scheduling           data (TimetableRepository)
   TimetableOptimizer      │
   ConstraintValidator     ▼
   ConflictDetector     database (DAOs, JDBC)
   ScheduleScorer          │
   ClashAnalyzer           ▼
                         MySQL university_timetable

 ai              Fasha (course-advice chatbot): .env config, context snapshot, Gemini HTTP client
                 (called by ui.AdvisorChatPanel; reads scheduling.ScheduleScorer, never the database)
 model           records passed between all layers
 datastructures  ArrayList, HashMap, HashSet, Stack used by all layers
```

Each layer only calls the layer below it. `scheduling` never touches the database: it works on lists it is given, so it can be tested without MySQL.

## Packages and classes

### `database`: talking to MySQL

| Class | Job |
|---|---|
| `DatabaseConfig` | Reads the user and password from `database.properties`; holds the fixed URL |
| `DatabaseConnection` | Opens a JDBC `Connection` for each query |
| `IntakeDAO` | `findAll()`: every intake with its program name |
| `CourseDAO` | `findCourses(intake)`, `findEarlierCourses(intake)`, `findLabTheory(courseIds)` |
| `TimetableSlotDAO` | `findSlots(intake, courseIds)` |
| `SqlUtil` | `placeholders(n)`: builds `?,?,?` for `IN (...)`; small helpers used by the portal's DAOs (`bind`, `queryInt`, `exists`, `update`, `insertReturningKey`, `likePrefix`) |

The same package also holds the Administration Portal's DAOs (`TeacherDAO`, `ProgramDAO`, `LabTheoryDAO`, `CurriculumDAO`, `OfferingDAO`, `DashboardDAO`, plus write methods in `CourseDAO`, `IntakeDAO` and `TimetableSlotDAO`). The optimizer does not use them; see [../admin-portal.md](../admin-portal.md).

Every query is a `PreparedStatement`, opened and closed with try-with-resources. See [database.md](database.md).

### `data`: the repository

`TimetableRepository` is the interface the service uses; `DatabaseRepository` implements it by calling the three DAOs. The service never sees SQL, so another data source (a file, a test stub) could be plugged in.

### `scheduling`: the rules and the optimizer

| Class | Job |
|---|---|
| `TimetableOptimizer` | Backtracking search for the best clash-free timetable; greedy fallback |
| `ConstraintValidator` | `isCompatible` (valid and no overlap) and `isValidSlot` |
| `ConflictDetector` | `overlaps`: same day and overlapping times |
| `ScheduleScorer` | The penalty score: days, gaps, late classes, start/end |
| `ClashAnalyzer` | Builds the clash graph of a finished timetable |

See [optimization.md](optimization.md).

### `ai`: Fasha, the course-advice chatbot

| Class | Job |
|---|---|
| `AdvisorConfig` | Reads `GEMINI_API_KEY` from `.env`. The model is fixed in code: `MODEL = "gemini-3.5-flash"` (free tier), with no fallback. `load()` never throws; `isConfigured()` / `problem()` say what is missing. The key is never put in messages or URLs |
| `AdvisorMessage` | record `(role, text)`: one chat turn, role `user` or `model` |
| `AdvisorContextBuilder` | `build(catalog, timetable, selected, clashes)`: a plain-text snapshot (intake; every course with code, title, CH, compulsory/elective, lab/theory parts, sections, selected or not; selected CH and lab load; the week by day with free days and gaps from `ScheduleScorer`; clashing pairs) |
| `AdvisorClient` | `ask(config, snapshot, history)`: one blocking `java.net.http.HttpClient` POST to the Gemini `generateContent` endpoint, with the strict system prompt, the snapshot and the last 16 turns. 8 s connect / 60 s for the answer. One model, one request: errors are reported, never retried on another model. Hand-written JSON writer and reader (`Json`, `JsonObject`), no libraries |
| `AdvisorException` | why there is no answer: `NOT_CONFIGURED`, `RATE_LIMITED` (with seconds to wait), `BUSY` (overloaded or too slow), `OFFLINE`, `BLOCKED`, `FAILED` |

The advisor only advises. It does not call the optimizer, the services or the database, and it changes nothing in the app.

### `service`: what the UI calls

| Class | Job |
|---|---|
| `TimetableService` | `getIntakes()`, `loadCatalog(intake)`, `optimize(catalog, selectedIds)` |
| `PlacementService` | `placeCourse`, `moveItem`, `availableOptions` |
| `TimetableEditHistory` | `reset`, `push`, `undo`, `redo` on two `Stack`s |

### `model`: the data types

| Type | Kind | Holds |
|---|---|---|
| `Intake` | record | a batch of students (FA24), its year, current semester, program name; `season()` |
| `Course` | record | id, code, title, credit hours, compulsory, earlier semester |
| `LabTheory` | record | a lab or theory part of a course: minutes, sessions per week |
| `TimetableSlot` | record | one real class: part, teacher, semester, section name, day, times |
| `TimetableItem` | record | a slot placed in the student's timetable + its occurrence number |
| `Timetable` | final class | the student's classes; never changed after creation |
| `CourseCatalog` | final class | everything for one intake, with id indexes |
| `EditSnapshot` | record | timetable + selected course ids (one undo step) |
| `OptimizationResult` | record | timetable, metrics, clash-free flag, problem message |
| `ScheduleMetrics` | record | days, gap minutes, earliest start, latest finish, score |
| `PlacementResult` | record | result of a drop: success, timetable, message, clash, course added |
| `TeachingDay` | constants | 09:00–20:00, Monday–Saturday (the range the optimizer reads) |
| `ClassPeriods` | constants | the portal's class periods: starts 09:00, 10:30, 12:00, 13:30, 15:00; day ends 16:30 |

### `datastructures`: lists, maps, sets, stacks

`ArrayList`, `HashMap`, `HashSet`, `Stack`: the project's own implementations, used instead of `java.util` collections. `ArrayUtil` holds the two array helpers the code needs (wiping a password array, sorting an `int[]`) so `java.util.Arrays` is not used either. See [../DSA.md](../DSA.md).

### Code rules

- **One entry point:** `main.Main`. The Administration Portal opens only from its **Admin** button.
- **Callbacks are lambdas or method references** (`event -> optimize()`, `this::loadCatalog`). An anonymous class is used only where the callback needs `this`, keeps state, or the type has more than one method (`SwingWorker`, `MouseAdapter`, `WeeklyGrid.DragHandler`).
- **No annotations except `@Override`.**
- **No comments in the source.** The `.java` files carry no `//` or `/* */` comments; every explanation lives in these docs (this folder, [../frontend/](../frontend/) and the overview pages).
- **No `java.util` collections** (`List`, `Map`, `Set`, `Arrays`, `Collections`, streams, Swing's `DefaultComboBoxModel`/`DefaultListModel`). Only the `datastructures` package. Interfaces and utilities that are not collections are still used: `Comparator`, `Iterator`, `Objects`, `java.util.function` interfaces, `java.util.concurrent.Callable`, logging and `regex.Pattern`.

## Design choices and why

- **The advisor is outside the core.** The chatbot sends the on-screen snapshot to Google Gemini and shows the reply. It is optional (no key: the panel says it is off) and cannot change any data, so the optimizer stays the only thing that builds timetables.
- **Read-only database.** The app only reads; the timetable a student builds lives in memory. Nothing to corrupt, no transactions needed.
- **Load once per intake, then work in memory.** Four queries build a `CourseCatalog`; optimizing and every drag-and-drop edit then run without SQL, in milliseconds.
- **Immutable data.** Records cannot change, and `Timetable` / `CourseCatalog` copy their lists in and out. So an undo snapshot can never be changed by a later edit, and the background thread and the UI thread can share them safely.
- **Sections are labels, not a table.** The optimizer only needs to know which classes belong together; a text column on each slot (`section_name`) is enough.
- **Own data structures.** The project implements its lists, maps, sets and stacks, as required; `CourseCatalog` builds hash indexes so lookups by id are O(1).
- **Exhaustive search with pruning** instead of a heuristic (genetic algorithm, simulated annealing): the problem is small, so the search can prove its answer is the best.