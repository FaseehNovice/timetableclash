# Administration Portal

A set of windows inside the same Swing application, for administrators. It edits the data the optimizer reads: teachers, courses and their lab/theory parts, programs, intakes, curricula, course offerings, teacher assignments and timetable slots. It uses the same MySQL database (`university_timetable`), the same `database.properties` login, the same theme and the same `datastructures` collections. The optimizer is unchanged and sees every change as soon as it reloads an intake.

## Starting it

```powershell
javac -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/main/Main.java
java -cp "out;lib/*" main.Main
```

`main.Main` is the project's only entry point; the portal has no `main` method of its own. Start the optimizer and click **Admin** in the button row next to Undo and Redo. That opens the login window (through `AdminPortalLauncher`); the administrator signs in with the `.env` credentials. `AdminLoginFrame` cannot be opened from outside `ui.admin`, and `AdminFrame` only opens with an authenticated session. Closing the portal then only closes the portal (it signs out), and the optimizer reloads its intakes and courses so the changes show at once. Only one portal window is open at a time.

Before the first start:

1. Create the database once with `sql/schema.sql` (command in `commands.txt`). It starts empty; everything is entered here. If the portal's tables are missing, the login screen says to run it.
2. Copy `.env.example` to `.env` in the project folder and set your own values:

```
ADMIN_USERNAME=ADMIN
ADMIN_PASSWORD=choose-a-password
```

`.env` is in `.gitignore`. The portal never creates, drops or alters tables when it starts.

## Login and sessions

| Rule | How it is done |
|---|---|
| Credentials come only from `.env` | `config.AdminCredentials` reads the file for each login attempt and wipes it right after. There is no default password and nothing in the database. |
| Missing or broken `.env` | The login screen shows a configuration error (file not found, line N is not `KEY=VALUE`, key missing, key twice, not UTF-8). Login is impossible until it is fixed. |
| Password never a `String` | `JPasswordField.getPassword()` gives a `char[]`; the file value is decoded straight into a `char[]`. Both are zeroed after the check, which runs in constant time. |
| Nothing printed | Credentials never reach a log or a message. |
| Brute force | After 5 wrong attempts in a row, logins pause for 30 seconds. |
| No dashboard without login | `AdminFrame` and `AdminPortal` can only be built from an `AdminSession`, and only `AdminAuthService.login` creates one. |
| Logout | Ends the session. Every service call goes through `TransactionRunner`, which refuses to run for an ended session, so even a screen left open cannot touch the database. |
| Restart | The session lives only in memory: every start asks for the login again. |

## Screens

| Screen | What it does |
|---|---|
| Dashboard | A "Figures" table of live counts (teachers, courses, programs, intakes, active offerings, scheduled classes, offerings without a teacher, offerings without classes, curriculum courses not offered, classes off the 90-minute periods, course parts not in whole periods; counts that need attention are amber), **Fit timetable to periods…** (see Class periods) and the two "needs work" tables (plain headings; their counts are in the Figures table). Double-click a figure to open its page, or a row to open the offering. |
| Teachers | Add, edit, delete, search. Teachers are shown by name only; a new teacher gets the next free id automatically. Details show the teacher's assigned course parts. "Reassign…" moves all of one teacher's assignments and classes to another (refused if the new teacher is busy then). Delete is refused while the teacher still teaches. |
| Courses | Add, edit, delete, search courses; below, the course's lab and theory parts (type, duration in whole 90-minute periods, sessions per week). **Set up for scheduling…** takes the selected course the rest of the way in one form (see below) and opens Timetable Slots with it. |
| Programs & Intakes | Programs and intakes side by side; intakes show the program name and can be filtered by program. |
| Sections | The sections of an intake, with their elective groups: courses offered, classes, and whether a teacher is missing. **Add section** (the next letter is suggested, e.g. FA24-BCS-D), **Rename** (the name changes on every offering and class, and the section's elective groups are renamed with it), **Delete** (an empty section at once; one with courses after a confirmation that names how many offerings and classes go with it). The selected section's courses and week are shown on the right: **Offer course…** (a course of the intake's current semester not yet offered to it), **Withdraw course**, **Assign teachers…** (opens the course in Offerings & Teachers) and **Edit timetable** (opens the section in Timetable Slots). |
| Curriculum | Program → intake → semester (or all semesters). Add a course, change its semester or compulsory/elective type, remove it. |
| Offerings & Teachers | Every curriculum course of the semester, offered or not: code, title, semester, intake, section, teacher(s), assignment status, scheduled classes. Offer a course to a section, assign a teacher to each part (with that teacher's week shown and clashes marked), rename a section, withdraw an offering. Search and status filter. |
| Timetable Slots | The timetable manager; see below. |
| Teacher Timetable | One teacher's week: classes (theory ink blue, lab muted teal, clashes red, combined classes drawn once) on a plain grid, with the classes and the free class periods as tables below. Click a class in the grid (or double-click it in the table) to open it in Timetable Slots and move or delete it. |

### Look

The portal uses the optimizer's own design language rather than a generic dashboard style:

- Flat pages on the dark background. Only the week grids sit on the rounded surface panel the optimizer uses for its timetable.
- Records are tables with the optimizer's course-list metrics: 28 px rows, 12 pt text, thin row lines, mixed-case 12 pt headers, a blue selected row. Status is coloured text (green done, amber partly, red missing), not badges.
- Captions and headers are in sentence case; colour is used only for meaning (theory, lab, clash, busy, status).
- The sidebar is a plain list; the selected page is a lighter row in Semibold.
- Each page header is one row: title and summary on the left, notifications in the middle, buttons on the right.

Every database call runs in a `SwingWorker`. While it runs the busy indicator spins and the screen's buttons are disabled, so nothing can be submitted twice. Success and error messages appear in the notification bar; rule violations stay inside the form so they can be corrected.

## Class periods

Classes follow fixed periods of 1 h 30 min: they start at **09:00, 10:30, 12:00, 13:30 or 15:00**, and the day ends at **16:30**. Every class fills whole periods: a theory class is one period (09:00–10:30), a lab usually two (09:00–12:00), so a two-period class can start at 13:30 at the latest. This is `model.ClassPeriods`:

- A lab/theory part lasts 90, 180, 270… minutes (Courses offers only those lengths).
- Every new or moved class starts at a period start and ends by 16:30 (`ScheduleService`).
- The week grids in the portal and in the optimizer show the periods, with a line and a label at each start.

**Fit timetable to periods** (Dashboard) brings existing data onto the periods in one step; the Dashboard counts "Classes off the 90-minute periods" and "Course parts not in whole periods" until it has been done. It first shows a preview listing every change, then, after confirmation, in one transaction (`PeriodFitService`):

1. lengthens every part to whole periods (60 → 90 minutes, 120 → 180);
2. moves every class that is not on the periods to the free period nearest its old time: the same day if possible, else the closest other day. "Free" means its section(s), the sections sharing students with them, and its teacher have no class then. A combined class (one teacher, one part, several sections) moves as one. The longest and most shared classes are placed first. Classes already on the periods stay where they are;
3. lists any class that finds no free period (placed at the nearest period with a clash, to fix by hand).

On the timetable the project used to ship (298 classes) it lengthened 19 parts and moved 159 classes, with no clash. Running it again finds nothing to do.

Until then, the grids mark a class off the periods with an amber dashed edge (the tooltip says why) and stretch past 16:30 when one ends later; dragging or saving such a class puts it on a period.

## The timetable manager (Timetable Slots)

Choose a **program**, an **intake** and a **section**. There is no semester picker: an intake's timetable is always for the semester it is in now (shown in the page subtitle), which is also the semester the optimizer shows its students.

- **Left:** the section's offered courses (its elective groups included, marked G1, G2…). A table with one row per course: the theory and lab parts as "scheduled / required" (green when done, amber when some are scheduled, grey when none are) and the teacher(s), red when one is missing. Click a row to select the course. "N not offered" counts curriculum courses of the semester that no section has yet; **Set up a course…** opens Courses.
- **Right:** the section's week. With a course selected, its classes are in full colour, the section's other courses are dimmed, and the times its teachers teach elsewhere are a red hatched band. **Week / List** switches to the same classes as a table.

What the administrator can do:

| Action | Result |
|---|---|
| **Drag a class** to another day or time | The outline snaps to the nearest period start where the class still ends by 16:30, and keeps the class length. While dragging it is checked against every rule: green "Move here", red "Clash", or green "Combined class" when the only problem is that the teacher teaches the same part to another section at exactly that time. On release the class is saved; a combined class is saved after a confirmation; a refused move leaves the class where it was, shows the reason, and opens the editor at the attempted time. |
| **Click a free period** | Opens the editor for a new class of the selected course at the start of the period clicked (the first part that still needs classes). Save adds it. |
| **Click a class** | Opens the editor: change the day and the start period (the end follows from the part's length), tick "combined class", **Save**, **Delete**, or **Cancel** (Esc). |

The editor is checked live with the same rules as the save, and every save re-checks inside its transaction, so the screen can never save something the rules forbid.

## From a new course to the timetable

A course in the catalogue is not yet schedulable. It needs, in order: lab/theory parts (Courses), a place in an intake's curriculum (Curriculum), an offering to a section (Offerings & Teachers) and a teacher for each part (Offerings & Teachers). Only then does it appear in Timetable Slots.

**Set up for scheduling…** on the Courses screen does the last three in one form and one transaction (`OfferingService.prepare`): choose the intake, semester, compulsory/elective, section and a teacher per part. Parts already in place are reused (a course already in the curriculum keeps its semester; an existing offering for the section is reused). The form warns when the semester is not the intake's current one, because the optimizer only lists an intake's current-semester courses.

Teachers have no login of their own; their timetables are changed by an administrator, from Timetable Slots or by clicking a class on Teacher Timetable.

## Offerings and assignments

Being in the curriculum does **not** make a course offered. An offering is an explicit row: "this curriculum course is taught to this section". The teacher is assigned per lab/theory part, because a lab and its theory may have different teachers (four sections in the current data do). Only the assigned teacher may teach that part's classes. Changing the teacher moves the part's existing classes to the new teacher in the same transaction, after checking the new teacher is free.

The placeholder teacher `TBA` counts as "not assigned" on the dashboard and is never checked for teacher clashes.

## Scheduling rules

`ScheduleService.save` checks all of these inside the transaction that writes the class (the screen runs the same check, read-only, to show problems early):

| Rule | Check |
|---|---|
| Time validity | Day is Monday–Saturday; start < end; the class starts at a period start (09:00, 10:30, 12:00, 13:30, 15:00) and ends by 16:30; its part lasts whole periods. |
| Offering and part | The offering exists, and the lab/theory part belongs to its course. |
| Teacher assignment | The part has an assigned teacher, and the class's teacher is that teacher. |
| Session duration | End − start equals the part's duration. |
| Sessions per week | The section does not already have `sessions_per_week` classes of the part. |
| Duplicate | The same part for the same section at the same day and start is rejected (also a unique key in MySQL). |
| Section clash | The section has no overlapping class. A section and its elective groups (`FA23-BCS-A` and `FA23-BCS-A G1`) share students, so they clash; two different groups (`G1`, `G2`) do not. |
| Teacher clash | The teacher has no overlapping class. Exception: a **combined class** (same part, other section, exactly the same time), which the administrator must allow with a tick box; the current data has 38 such joint classes. |

**Concurrency.** Saves take row locks in one fixed order (intake, teacher(s), offering, slot) with `SELECT … FOR UPDATE` under READ COMMITTED, so two administrators saving at the same moment are checked one after the other. A deadlock is retried once.

## Deleting safely

No foreign key cascades. A delete that would orphan data is refused with the reason and the way forward:

| Delete | Refused while | Way forward |
|---|---|---|
| Teacher | they have assignments or classes | Reassign… |
| Course | it is in a curriculum or has classes | remove from curricula first; its lab/theory parts are deleted with it |
| Lab/theory part | it has assignments or classes; duration changes while it has classes; sessions/week below what a section already has | remove those classes first |
| Program | it has intakes | delete/move the intakes |
| Intake | it has curriculum, offerings or classes | remove those first; its empty sections are deleted with it |
| Section | it has offered courses or classes, unless the administrator confirms deleting them too | delete the section with its elective groups, offerings, assignments and classes (one transaction); the courses stay in the curriculum |
| Curriculum entry | the course is offered (also: its semester cannot change) | withdraw the offerings |
| Offering | it has classes, unless the administrator confirms deleting them too | withdraw and delete N classes (one transaction) |
| Assignment | its part has classes | delete the classes, or assign another teacher |

## Code layout

| Layer | Package | Classes |
|---|---|---|
| Entry | `main`, `ui` | none of its own: `Main` → `TimetablePanel`'s **Admin** button → `AdminPortalLauncher` |
| Configuration | `config` | `AdminCredentials`, `ConfigurationException` |
| UI | `ui.admin` | `AdminLoginFrame`, `AdminFrame`, one `…Page` per screen (`SectionsPage` for Sections), `WeeklyGrid`, `IntakeSelector`, `FormDialog`, `AdminDialogs`, `AdminUI`, `AdminTheme`, `BusyIndicator`, `RowTableModel` |
| Services | `service.admin` | `AdminAuthService`, `AdminSession`, `AdminPortal` (all services of one session), `TransactionRunner`, `DashboardService`, `TeacherService`, `CourseService`, `AcademicService`, `CurriculumService`, `OfferingService`, `SectionService`, `ScheduleService`, `PeriodFitService`, `ConflictRules`, `Inputs`, `ValidationException`, `AdminErrors` |
| DAOs | `database` | new: `TeacherDAO`, `ProgramDAO`, `LabTheoryDAO`, `CurriculumDAO`, `OfferingDAO`, `SectionDAO`, `DashboardDAO`; extended: `CourseDAO`, `IntakeDAO`, `TimetableSlotDAO`, `SqlUtil` |
| Models | `model` | new records: `Teacher`, `TeacherSummary`, `Program`, `ProgramSummary`, `CourseSummary`, `CurriculumEntry`, `CourseOffering`, `TeacherAssignment`, `TeacherCourse`, `OfferingRow`, `AdminSlot`, `SlotRequest`, `FreePeriod`, `DashboardStats`, `Section`, `PartChange`; `ClassPeriods` (the period rule) |

Screens never contain SQL. Admin DAO methods take a `Connection`, so a service can run several of them in one transaction through `TransactionRunner.write`. Errors are turned into plain messages by `AdminErrors` (lost connection, duplicate key, missing table…); the technical details go to the log on stderr, never to the window.
