# TimeTableClash: documentation

A Java Swing desktop app that builds a clash-free, compact weekly timetable for a CUI Abbottabad BS Computer Science student from the university's published class schedule, stored in MySQL. It uses no Java collection classes: lists, maps, sets and stacks come from the project's own `datastructures` package.

The main window also has **Fasha**, a course-advice chatbot built by Faseeh Ur Rehman and Shaheer Zeb Khan, opened from the **Fasha** button next to **Optimize**. It reads the courses and timetable on screen and advises students of any program or university in the database whether to drop, keep or pick a course. It only advises and never writes to the database. It uses the free Google Gemini model `gemini-3.5-flash` and needs `GEMINI_API_KEY` in `.env`. See [ai-explained.md](ai-explained.md).

The project also contains an **Administration Portal**, opened from the optimizer's **Admin** button (`main.Main` is the only entry point), for administrators that edits the same database: see [admin-portal.md](admin-portal.md).

## Documents

| Document | Read it to learn |
|---|---|
| **Overview** | |
| [flows-explained.md](flows-explained.md) | **Start here if you're new.** Every flow in plain English: which function does what, step by step, with a glossary |
| [optimizer-explained.md](optimizer-explained.md) | **How the optimizer works, in short**: tasks, the backtracking search, scoring, fallback |
| [ai-explained.md](ai-explained.md) | **How Fasha, the AI course advisor, works**: setup, the screen snapshot, the instructions, the Gemini request, errors, privacy |
| [DSA.md](DSA.md) | **The data structures**: the `datastructures` package (ArrayList, HashMap, HashSet, Stack), how each is built, and where the app uses it |
| [admin-portal.md](admin-portal.md) | **The Administration Portal**: login from `.env`, every screen, offerings and assignments, scheduling rules, safe deletion |
| [faq.md](faq.md) | Short answers to common questions |
| [uml-class-diagram.md](uml-class-diagram.md) | UML class diagram of the key classes, records and relationships |
| [components-diagram.md](components-diagram.md) | Component diagram of the packages and the MySQL connection |
| **Backend** | |
| [backend/architecture.md](backend/architecture.md) | Layers, packages, classes, design choices |
| [backend/flow.md](backend/flow.md) | What happens in the backend for each user action |
| [backend/optimization.md](backend/optimization.md) | **How the optimizer works, step by step**, with scoring, a worked example and measured speed |
| [backend/code-explained.md](backend/code-explained.md) | Startup, configuration, loading a catalog, drag-and-drop edits and undo/redo, explained |
| [backend/database.md](backend/database.md) | Tables, every SQL query, setup |
| [database-er-diagram.md](database-er-diagram.md) | **ER diagram (crow's foot)** of all 10 tables. Open [database-er-diagram.html](database-er-diagram.html) in a browser to see it drawn. |
| **Frontend** | |
| [frontend/flow.md](frontend/flow.md) | What the UI does for each user action |
| [frontend/code-explained.md](frontend/code-explained.md) | Every UI class and its important code |

**Suggested reading order:** this page → [flows-explained.md](flows-explained.md) → [DSA.md](DSA.md) → [backend/optimization.md](backend/optimization.md) → the flow documents → the rest as needed.

## The system in one picture

```
 ┌──────────────── Java desktop app (one process) ────────────────┐
 │                                                                 │
 │  FRONTEND  ui/                       BACKEND                    │
 │  ┌─────────────────────────┐        ┌────────────────────────┐  │
 │  │ CourseSelectionPanel    │        │ service/               │  │
 │  │ TimetableGrid           │ events │  TimetableService      │  │
 │  │ CourseListPanel     ────┼──────► │  PlacementService      │  │
 │  │ MainFrame (controller)  │◄───────┤  TimetableEditHistory  │  │
 │  └─────────────────────────┘ results│ scheduling/            │  │
 │                                     │  TimetableOptimizer …  │  │
 │       both sides use model/ and     │ data/ + database/      │  │
 │       datastructures/               └───────────┬────────────┘  │
 └─────────────────────────────────────────────────┼───────────────┘
                                                   │ JDBC (read only)
                                            ┌──────▼──────────┐
                                            │ MySQL           │
                                            │ university_     │
                                            │ timetable       │
                                            └─────────────────┘
```

## The words used everywhere

| Word | Table | Java type | Meaning |
|---|---|---|---|
| Intake | `intakes` | `Intake` | A batch of students, e.g. **FA24** (admitted Fall 2024), and the semester they are in now |
| Course | `courses` | `Course` | e.g. Data Structures, 4 credit hours |
| Curriculum | `curriculum` | (`Course.compulsory`) | Which courses an intake studies in which semester, and whether each is compulsory |
| Lab/theory | `lab_theory` | `LabTheory` | A part of a course: e.g. theory = 2 classes × 90 min a week, lab = 1 × 180 min |
| Timetable slot | `timetable_slots` | `TimetableSlot` | One real class in the university timetable: a lab or theory class of one section, at a fixed day and time, with a teacher |
| Section | `timetable_slots.section_name` | `TimetableSlot.sectionName()` | A text label such as `FA24-BCS-A` (or `FA23-BCS-A G1` for an elective group). A student takes every class of a course from one section |
| Timetable item | – | `TimetableItem` | One class in the *student's* timetable: a chosen slot plus which weekly occurrence it fills |

## What happens, in five steps

1. **Start:** `main.Main` reads `database.properties`, checks it can reach MySQL, and opens the window.
2. **Pick an intake** (Session + Year): the backend runs 4 SQL queries and returns a `CourseCatalog` with the intake's courses, their lab/theory parts and every timetable slot the student could attend.
3. **Optimize:** click the courses you want (none are pre-selected). The backtracking optimizer picks one section per course and one slot for every weekly class, with no clashes, scoring for fewest days, fewest gaps and early hours. It runs in memory, without SQL, in milliseconds.
4. **Adjust:** click cards to add or remove courses (re-optimizes), drag courses or classes onto highlighted slots to switch section, delete from the course list, undo or redo.
5. **Close:** nothing is saved. The database is only read.

## Project layout

```
TimeTableClash/
├── database.properties        line 1: db_user=…, line 2: db_password=…  (not in Git)
├── .env                       ADMIN_USERNAME / ADMIN_PASSWORD for the portal  (not in Git)
├── .env.example               template for .env
├── commands.txt               how to create the database, compile and run  (not in Git)
├── lib/
│   └── mysql-connector-j-9.7.0.jar   JDBC driver
├── sql/
│   └── schema.sql   creates the database and its 10 tables (empty)
├── out/                       compiled classes (build output)
├── docs/                      ← you are here
└── src/
    ├── main/            Main                           entry point
    ├── ui/              MainFrame, panels, grid, list   FRONTEND
    │   ├── components/  card, buttons, notifications, PlaceholderField
    │   └── admin/       Administration Portal: login, AdminFrame, one page per screen
    ├── service/         TimetableService, PlacementService, TimetableEditHistory   BACKEND
    │   └── admin/       the portal's services (auth, CRUD, scheduling, period fit)
    ├── scheduling/      TimetableOptimizer, ConstraintValidator, ConflictDetector,
    │                    ScheduleScorer, ClashAnalyzer                              BACKEND
    ├── data/            TimetableRepository, DatabaseRepository                    BACKEND
    ├── database/        DatabaseConfig, DatabaseConnection, IntakeDAO, CourseDAO,
    │                    TimetableSlotDAO, SqlUtil, and the portal's DAOs           BACKEND
    ├── config/          AdminCredentials (reads .env)
    ├── model/           records shared by both sides
    └── datastructures/  ArrayList, HashMap, HashSet, Stack, ArrayUtil   used by every package
```

## Build and run

The commands are also in [commands.txt](../commands.txt) in the project folder.

From the project folder, with MySQL running and `sql/schema.sql` imported:

```powershell
javac -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/main/Main.java
java -cp "out;lib/*" main.Main
```

Requirements: JDK 17 or newer (the code uses records, `switch` expressions and `instanceof` patterns), and MySQL 8 or newer.
