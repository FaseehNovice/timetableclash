# Every flow in the app, explained in plain English

This document describes **everything that can happen** in the app, from the moment you type the start command to the moment you close the window. For each thing you can do (a "flow"), it lists, step by step, **which function runs and what it does**.

It's written to be read from top to bottom. Part 1 explains every word used later, so nothing in Parts 2 and 3 should be unfamiliar. If a word is unclear, look it up in Part 1.

---

## Contents

**Part 1: Words you need first**
- 1.1 Words about the university data
- 1.2 Words about the timetable
- 1.3 Words about Java and programming
- 1.4 The main pieces of this program
- 1.5 How to read the step lists

**Part 2: The flows**
- Flow 1: Compiling the program
- Flow 2: Starting the program
- Flow 3: The window opens and the list of intakes is loaded
- Flow 4: Choosing a session and a year (loading an intake)
- Flow 5: The first timetable is built automatically
- Flow 6: How the optimizer finds the best timetable
- Flow 7: Clicking a course card (select or deselect a course)
- Flow 8: The "Select all core" button
- Flow 9: The "Clear" button
- Flow 10: Typing in the search box
- Flow 11: The "Optimize" button
- Flow 12: Dragging a course card onto the timetable
- Flow 13: Dragging a row from the course list onto the timetable
- Flow 14: Dragging a class block that is already on the timetable
- Flow 15: Clicking the bin icon to remove a course
- Flow 16: Undo (button or Ctrl+Z)
- Flow 17: Redo (button or Ctrl+Y)
- Flow 18: The "Reset" button
- Flow 19: The refresh that happens after every change
- Flow 20: Messages in the notification bar
- Flow 21: Moving the mouse around (hover effects)
- Flow 22: Doing things quickly, one after another (outdated results)
- Flow 23: Closing the program

**Part 3: Quick reference**
- 3.1 Every function and which flows use it
- 3.2 Every message the app can show, and what causes it

---

# Part 1: Words you need first

## 1.1 Words about the university data

**Program.** A degree, for example "BS Computer Science". The database holds one program.

**Intake (also called "batch").** The group of students who started in the same term, for example **FA24** (students who started in Fall 2024) or **SP25** (Spring 2025). "FA" means Fall and "SP" means Spring. In the database it's a row of `intakes`; in the code it's an `Intake`. Each intake is currently in a certain semester (`current_semester`): FA26 is in semester 1, FA24 is in semester 5, and so on.

**Semester.** One half-year of study, numbered 1 to 8. It is just a number: there is no semesters table.

**Section.** Students of one intake are split into classes called sections, for example **FA24-BCS-A** and **FA24-BCS-B**. Each section has its own timetable published by the university. In the database a section is only a **text label** on each timetable slot (`section_name`); there is no sections table.

**Group.** Some courses, usually electives, are split further inside a section into groups like **G1** and **G2**. The group is part of the section label: "FA23-BCS-A G1".

**Course.** A subject, for example "Calculus". It has a code (like MTH104), a title, and **credit hours (CH)**, which measure how much the course is worth (usually 1 to 4).

**Core course (compulsory course).** A course every student in that semester must take.

**Elective course.** A course the student may choose.

**Curriculum.** Which courses an intake studies in which semester (the `curriculum` table).

**Earlier-semester course.** A course that belongs to a lower semester but is being taught this term. A student may take it again (if they failed) or catch up on it (if they missed it).

**Lab/theory part.** What a course needs every week, one row per part. Example: "Calculus theory: 2 classes of 90 minutes each" or "Programming lab: 1 class of 180 minutes". In the database it's a row of `lab_theory`; in the code it's a `LabTheory`.

**Theory class / lab class.** A theory class is a normal lecture in a classroom. A lab class is practical work in a computer lab.

**Timetable slot.** One real class from the university's published timetable: a lab/theory part of a course, a section, a teacher, a day, a start time and an end time. Example: "Calculus theory, FA24-BCS-A, Dr. X, Monday 09:00 to 10:30". In the database it's a row of `timetable_slots`; in the code it's a `TimetableSlot`. A slot is the thing that actually gets placed into a timetable.

**TBA.** "To Be Announced": a placeholder teacher name used when the university hasn't assigned a teacher yet.

## 1.2 Words about the timetable

**Timetable.** Your personal weekly plan: the list of slots you'll attend. In the code it's a `Timetable`, a list of `TimetableItem`s.

**Timetable item.** One slot placed in your timetable, plus whether it's the 1st or 2nd weekly class of its lab/theory part (the **occurrence number**).

**One section per course.** You register for a whole class, not single lectures, so **all classes of a course must come from the same section** (the same `sectionName`). Example: both Calculus lectures from FA24-BCS-A.

**Clash.** Two classes in your timetable at the same time on the same day, so you'd have to be in two places at once. Classes that only touch (one ends at 10:30, the next starts at 10:30) aren't a clash. Clashing classes are shown in **red**.

**Combined class.** Sometimes several sections, or several semesters, sit in **one** lecture together: same teacher, same time. The program recognizes this so it doesn't treat identical copies as different choices.

**Compact timetable.** A timetable with few days at university, little waiting time between classes, and early hours. That's what "best" means in this app.

**Gap (idle gap).** Waiting time between two of your classes on the same day. Example: a class ends at 10:30 and the next starts at 11:00, a 30-minute gap.

**Score.** A number the program calculates for each timetable to measure how compact it is. **Lower is better.** See Flow 6.

**Optimizer.** The part of the program that tries combinations of slots and finds the one with the lowest score and no clashes.

**Best timetable.** While searching, the optimizer finds many complete, clash-free timetables. It remembers only the one with the lowest score so far, and shows you that one.

**Best effort timetable.** When no clash-free timetable is possible, the optimizer builds the one with the **fewest** clashes instead.

**Other Option.** A class from a **different section** of one of your selected courses that would fit into your current timetable without causing a clash. The optimizer didn't pick it because it makes the timetable less compact, but you could switch to it.

**Undo history.** The program remembers every version of your timetable on two **stacks** (undo and redo), so you can step back (undo) and forward (redo).

**Snapshot.** One saved version in the undo history: the timetable plus which courses were selected at that moment. In the code it's an `EditSnapshot`.

## 1.3 Words about Java and programming

**Source code / `.java` file.** The text of the program that people write and read. It lives in the `src` folder.

**Compiling.** Translating `.java` files into `.class` files that Java can run. Done with the `javac` command. The `.class` files go into the `out` folder.

**JVM (Java Virtual Machine).** The program started by the `java` command. It runs the `.class` files.

**Classpath (`-cp`).** The list of folders and `.jar` files where Java looks for code. Here it's `out` (our compiled code) plus `lib/*` (the MySQL driver).

**`.jar` file.** A zip file full of `.class` files written by someone else. `lib/mysql-connector-j-9.7.0.jar` is the **MySQL driver**: code that knows how to talk to a MySQL database.

**Package.** A folder that groups related code. This program has the packages `main`, `ui`, `ui.components`, `service`, `scheduling`, `data`, `database`, `model` and `datastructures`. A class's full name includes its package: the `Main` class in the package `main` is `main.Main`.

**Class.** A named bundle of data and functions, defined in one `.java` file with the same name. `MainFrame.java` defines the class `MainFrame`.

**Function (method).** A named piece of code that does one job. In Java, functions belong to classes and are called **methods**. This document writes them as `ClassName.methodName()`. Example: `MainFrame.optimize()` is the `optimize` function inside the `MainFrame` class.

**Calling a function.** Asking a function to run. When function A "calls" function B, A waits until B is done, then continues.

**Returning.** When a function finishes, it can hand back a result. "Returns a list of courses" means its answer is a list of courses.

**Object.** One concrete thing made from a class. There's one `MainFrame` object (the window), one `CourseCard` object per course, and so on.

**Record.** A simple kind of class in Java that only holds data and **can't be changed** after it's created. Most data types here (`Course`, `LabTheory`, `TimetableSlot`, …) are records. Because they can't change, they're safe to pass around.

**Data structure.** A way of storing many values: a **list** (`ArrayList`, values in order), a **map** (`HashMap`, find a value by its key, like a course by its id), a **set** (`HashSet`, "is this in it?") or a **stack** (`Stack`, last in, first out). The project writes its own, in the `datastructures` package, instead of using Java's built-in collection classes. See [DSA.md](DSA.md).

**`null`.** "Nothing": the value of something that doesn't exist yet. Example: while an intake is loading, the catalog is `null`.

**Event.** Something the user does: a click, a key press, a mouse move, a drag. Swing notices events and runs the functions that were registered for them.

**Listener (callback, handler).** A function you hand to another object, saying "run this when X happens". Example: the main window gives the left panel a listener meaning "when the selected courses change, run this". In code you see methods like `setSelectionListener(...)`, `setDropHandler(...)`, `setRemoveListener(...)` and `addActionListener(...)`, which all register a listener.

**Swing.** Java's built-in toolkit for desktop windows: buttons, lists, text boxes, drawing. The whole user interface is built with Swing.

**Painting / repaint.** Swing draws ("paints") each part of the window by calling its `paintComponent` function. Calling `repaint()` asks Swing to redraw that part soon, using the newest data.

**Thread.** A separate line of work inside a running program. A program can do several things at once by using several threads.

**EDT (Event Dispatch Thread).** Swing's single thread for everything visible: handling clicks and drawing. If something slow runs on the EDT, the window **freezes** until it's done. So slow work must happen elsewhere.

**Background thread / `SwingWorker`.** A helper that runs slow work (database loading, optimizing) on a different thread. It has two parts:
- `doInBackground()`: the slow work, on the background thread, so the window stays responsive.
- `done()`: runs **on the EDT** when the work is finished. This is where the result is used and the window updated.

**Database.** A program (here **MySQL**) that stores data in tables. Our database is called `university_timetable`.

**Table, row, column.** A database table is like a spreadsheet: each **row** is one thing (one course, one timetable slot), each **column** is one property (title, day, start time).

**SQL / query.** SQL is the language for asking a database for data. A query is one question, e.g. "give me all courses of semester 5". `SELECT` means "read". This app only reads and never changes the database.

**JDBC.** Java's standard way of sending SQL to a database and getting rows back. The MySQL driver `.jar` implements it.

**Connection.** An open line between the program and the database. This app opens a new connection for each query and closes it straight after.

**DAO (Data Access Object).** A class whose only job is to run SQL queries and turn the rows into Java objects. Here: `IntakeDAO`, `CourseDAO` and `TimetableSlotDAO`.

**Repository.** A class that hands out data without the caller needing to know where it comes from. `DatabaseRepository` gets it from the DAOs.

**Service.** A class that does a bigger job by combining smaller ones. `TimetableService` loads data and runs the optimizer. `PlacementService` handles drag-and-drop changes.

**Drag and drop.** Pressing the mouse on something, moving while holding the button, and releasing somewhere else. Swing carries a small piece of text (the **payload**) from where you started to where you release.

**Payload (`DragPayload`).** The text the program attaches to a drag to say what's being dragged. A whole course looks like `timetable-drag:COURSE:17:0:0` (course number 17). One class block on the grid looks like `timetable-drag:SESSION:17:42:1` (course 17, lab/theory part 42, occurrence 1).

## 1.4 The main pieces of this program

| Name | What it is, in plain words |
|---|---|
| `Main` | The starting point. Checks the database and opens the window. |
| `MainFrame` | **The window itself and the "boss" of the screen.** It holds the current state (which intake, which courses are selected, the current timetable, the undo history), reacts to everything you do, asks the backend for answers, and tells every part of the screen what to show. |
| `CourseSelectionPanel` | The **left side**: Session and Year dropdowns, search box, course cards, "Select all core" and "Clear" buttons. |
| `CourseCard` | One course in the left list: name, credit hours, teacher, and a drag handle `≡` on the right. |
| `TimetablePanel` | The **right side**: title, summary line, the Optimize, Undo, Redo, **Admin** (opens the administration login, see [admin-portal.md](admin-portal.md)) and Reset buttons, the colour legend, the message bar, the grid and the list. |
| `TimetableGrid` | The **weekly grid**: Monday to Saturday down the side, 09:00 to 20:00 across the top, with coloured class blocks. It sits in a scroll pane (`JScrollPane`) and scrolls if the window is small. |
| `CourseListPanel` | The **table under the grid**: every class of your selected courses, plus the "Other Option" classes. Has the bin icon. |
| `NotificationComponent` | The **message bar** (green, blue, amber or red) that shows what just happened. |
| `TimetableService` | Backend: loads an intake's data from the database and runs the optimizer. |
| `TimetableOptimizer` | Backend: **the optimizer**, which searches for the best timetable. |
| `ConstraintValidator` | Backend: answers "is this slot allowed here?" |
| `ConflictDetector` | Backend: answers "do these two classes overlap?" and "do they need the same teacher?" |
| `ScheduleScorer` | Backend: calculates a timetable's score. |
| `ClashAnalyzer` | Backend: finds all clashing classes in a timetable. |
| `PlacementService` | Backend: applies drag-and-drop changes and finds "Other Option" classes. |
| `TimetableEditHistory` | Backend: the undo/redo memory (two stacks). |
| `DatabaseRepository`, `IntakeDAO`, `CourseDAO`, `TimetableSlotDAO` | Backend: read data from MySQL. |
| `DatabaseConfig`, `DatabaseConnection` | Backend: know where the database is and open connections to it. |
| `CourseCatalog` | **Everything loaded for one intake**, kept in memory: the intake, its courses, their lab/theory parts, and all possible slots. |
| `ArrayList`, `HashMap`, `HashSet`, `Stack` | The project's own **data structures** (`datastructures` package), used everywhere instead of Java's collection classes. |

## 1.5 How to read the step lists

Each flow has numbered steps. Each step names:
- the **function** that runs (`ClassName.method()`) and its file,
- **what it does** in plain words,
- sometimes **[background]**, meaning it runs on a background thread so the window doesn't freeze. Everything else runs on the EDT.

When a step says "see Flow N", the same thing happens as described in that flow.

---

# Part 2: The flows

## Flow 1: Compiling the program

**You type:** `javac -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/main/Main.java`

1. `javac` (the Java compiler) opens `src/main/Main.java`.
2. It sees which other classes `Main` uses (`MainFrame`, `DatabaseConfig`, …), finds their `.java` files in `src` (that's what `-sourcepath src` is for), and keeps following those links until it has every class the program needs.
3. It checks the whole program for mistakes. If there's one, it prints an error and creates nothing.
4. It writes one `.class` file per class into the `out` folder (`-d out`). `-cp "lib/*"` lets it see the MySQL driver. `-encoding UTF-8` makes it read special characters (like "–" and "·") correctly.

No program code runs during compiling. It's only translation.

## Flow 2: Starting the program

**You type:** `java -cp "out;lib/*" main.Main`

1. **The JVM starts** and looks in `out` and `lib` for the class `main.Main`.

2. **`Main.main()`** (`src/main/Main.java`) runs first. Every Java program starts at a function called `main`.
   - It hands the rest of the start-up to the EDT with `SwingUtilities.invokeLater(...)`, because everything that touches the window must happen there.

3. **`Theme.apply()`** (`src/ui/Theme.java`) sets the dark colours and fonts for every standard Swing part (text boxes, dropdowns, tooltips, tables, scroll bars), so they all match.

4. **`DatabaseConfig.load()`** (`src/database/DatabaseConfig.java`) works out **how to log in**:
   - It opens the file `database.properties` in the folder you started the program from (the project folder).
   - It reads the **first line** (`db_user=root`) and the **second line** (`db_password=…`). **`valueOf()`** keeps the part after `=` on each line.
   - If the file isn't there, it stops with "Could not read database.properties: …" (shown in step 6).
   - The address is always `jdbc:mysql://localhost:3306/university_timetable`, meaning "MySQL on this computer, port 3306, database university_timetable".

5. **`new DatabaseConnection(config)`** creates the object that will open connections later using those settings.

6. **`Main.fail()`** runs only if step 4 failed (no `database.properties`): it prints the message in the terminal, shows it in a pop-up window titled "Database Error", and then **ends the program** (`System.exit(1)`; the 1 means "ended with an error").
   - The database itself is **not** contacted during start-up. If MySQL isn't running, the password is wrong or the driver is missing, you find out in Flow 3: the window opens and shows "Could not load intakes: …" in red.

7. **`new DatabaseRepository(connection)`** (`src/data/DatabaseRepository.java`) creates the three query helpers: `IntakeDAO`, `CourseDAO` and `TimetableSlotDAO`.

8. **`new MainFrame(repository)`** creates the window. See Flow 3.

9. **`MainFrame.showMaximized()`** makes the window fill the screen and become visible.

## Flow 3: The window opens and the list of intakes is loaded

1. **`MainFrame` constructor** (the code that runs when a `MainFrame` object is created) does the following, in order:
   - Creates **`TimetableService`** (the backend helper for loading and optimizing), **`PlacementService`** (for drag and drop) and **`TimetableEditHistory`** (for undo/redo).
   - Creates the left panel (**`CourseSelectionPanel`**) and the right panel (**`TimetablePanel`**). The right panel creates the grid, the course list, the buttons, the legend and the message bar.
   - Sets the window title to "COMSATS Timetable Optimizer · MySQL database". The last part comes from **`TimetableService.sourceName()`**.
   - Says that closing the window ends the program.
   - Makes the left panel about 27% of the screen width (between 390 and 520 pixels).
   - Calls **`MainFrame.wire()`**, which **connects every button and event to the function that handles it**:
     - Session/Year changed → `MainFrame.loadCatalog()`
     - course selection changed → set the selection, then `MainFrame.optimize()`
     - something dropped on the grid → `MainFrame.handleDrop()`
     - bin icon clicked → `MainFrame.removeCourse()`
     - Optimize, Undo, Redo, Reset buttons → `optimize()`, `undo()`, `redo()`, `reset()`
     - Ctrl+Z → `undo()`, Ctrl+Y → `redo()`. **`MainFrame.bind()`** sets these shortcuts up so they work wherever the cursor is in the window.
   - Calls **`TimetableEditHistory.reset()`** with an empty timetable, so the undo history starts with "nothing".
   - Calls **`MainFrame.refresh()`** (Flow 19) so the screen shows its empty state. The grid says "Choose a session and intake year to load courses."
   - Calls **`MainFrame.loadIntakes()`**.

2. **`MainFrame.loadIntakes()`** starts a background job, because asking the database takes time:
   - **[background] `TimetableService.getIntakes()`** → **`DatabaseRepository.findIntakes()`** → **`IntakeDAO.findAll()`**. That last one runs the SQL "give me every intake, newest year first" on the `intakes` table (joined with `programs` for the program name) and turns each row into an `Intake` (id, name like FA24, year, current semester, program name).
   - When it finishes, **`done()`** (on the EDT) hands the list to **`CourseSelectionPanel.setIntakes()`**.
   - If it failed, the message bar shows "Could not load intakes: …" in red.

3. **`CourseSelectionPanel.setIntakes()`** fills the **Year** dropdown:
   - **`Intake.season()`** looks at each intake's name: starts with "FA" → "Fall", starts with "SP" → "Spring", anything else → ignored.
   - It collects the different years in a `HashSet` (so each appears once), sorts them newest first, and puts them in the Year dropdown. The first (newest) year becomes selected. The Session dropdown already shows "Fall", its first entry.
   - While filling the dropdown it sets a flag called `updatingCombos`, so the dropdown change doesn't trigger loading too early.
   - Then it calls **`CourseSelectionPanel.intakeChanged()`** once. With the current data that's **Fall + 2026 = FA26**. Go to Flow 4.

## Flow 4: Choosing a session and a year (loading an intake)

**When:** at start-up (automatically, as above), or whenever you change the **Session** or **Year** dropdown.

1. **`CourseSelectionPanel.intakeChanged()`** (`src/ui/CourseSelectionPanel.java`):
   - Reads the chosen session ("Fall" or "Spring") and year.
   - Looks for the intake with that year whose name starts with FA (for Fall) or SP (for Spring).
   - **If there's no such intake** (for example Spring 2027): it shows "No Spring 2027 intake." under the dropdowns, replaces the course list with "There is no Spring intake for 2027. Choose another session or year." (**`CourseSelectionPanel.showLoading()`**), and tells the main window "no intake" by passing `null`. Then **`MainFrame.loadCatalog(null)`** clears everything (step 2 below) and stops. The grid says "Choose a session and intake year to load courses."
   - **If it exists:** it shows "Loading FA24…" and tells the main window which intake was chosen.

2. **`MainFrame.loadCatalog(intake)`** (`src/ui/MainFrame.java`):
   - Increases two counters, `catalogRequest` and `optimizeRequest`. They're used to ignore results of jobs that are now outdated (Flow 22).
   - **Forgets the old intake**: catalog = nothing, selected courses = none, timetable = empty, "optimized version" = none. Resets the undo history (**`TimetableEditHistory.reset()`**), clears the message bar (**`NotificationComponent.clear()`**) and calls **`refresh()`** (Flow 19) so the screen empties.
   - Shows "Loading courses for FA24…" in the left panel (**`CourseSelectionPanel.showLoading()`**).
   - Starts a background job:

3. **[background] `TimetableService.loadCatalog(intake)`** (`src/service/TimetableService.java`) collects **everything needed for this intake** with 4 database questions:
   1. **`CourseDAO.findCourses()`**: "Which courses does this intake study in its current semester?" (the `curriculum` table). Core courses come first. Each row becomes a `Course` (code, title, credit hours, core or not).
   2. **`CourseDAO.findEarlierCourses()`**: "Which courses of **lower** semesters are being taught this term?" Each becomes a `Course` whose `earlierSemester` is that semester. Ones already in the list from question 1 are skipped (a `HashSet` of ids remembers them).
   3. **`TimetableSlotDAO.findSlots()`**: "Give me every real class of those courses that this student could attend." That means slots of intakes in this semester or lower, the right length, and between 09:00 and 20:00. The student's own intake's sections come first in the list. Each row becomes a `TimetableSlot`.
      - Then **`TimetableService.withoutDuplicateSections()`** removes **exact copies**: when two sections share a combined class (same course, same times, same teacher), only the first one is kept (the student's own intake, because it's listed first). Otherwise the optimizer would waste time on identical choices.
      - Courses with **no** slots left are dropped. They're not taught this term, so they get no card.
   4. **`CourseDAO.findLabTheory()`**: "What lab and theory parts does each remaining course have?" Each row becomes a `LabTheory`.
   - Finally everything is packed into one **`CourseCatalog`**, which builds `HashMap` indexes (course by id, slots by course, …) and is returned.

   Every DAO function works the same way: open a connection (**`DatabaseConnection.getConnection()`**), send the SQL with the values filled in safely, read each row and turn it into a Java object, close the connection.

4. **`done()`** inside `MainFrame.loadCatalog()` (back on the EDT):
   - **If the counter changed** while loading (you picked another intake in the meantime), the result is thrown away.
   - **If loading failed:** the left panel shows "Could not load courses." and the message bar shows "Could not load courses: (reason)" in red.
   - **If it worked:**
     - Stores the catalog.
     - **Selects nothing.** Every course starts unticked; you choose them yourself.
     - **`CourseSelectionPanel.setCatalog()`** builds one **`CourseCard`** per course. Each card shows the course name, credit hours and the "main" teacher, which **`CourseCatalog.primaryTeacher()`** works out as the teacher who teaches most of that course's classes, with lectures counting three times as much as labs. It writes the intake summary (e.g. "FA24 · BS Computer Science · Semester 5"). Then **`CourseSelectionPanel.rebuildCards()`** puts the cards on screen in groups: **CORE**, **ELECTIVE**, then **EARLIER SEMESTER 1, 2, …** Selected cards are drawn blue (none at first).
     - Marks this as a "fresh start" for the undo history (`freshHistory = true`).
     - Calls **`MainFrame.optimize()`**. Go to Flow 5.

## Flow 5: The first timetable is built automatically

This is Flow 11 (the Optimize button), started automatically after an intake loads. Because no course is selected yet, the first timetable is **empty**. It fills as soon as you tick courses (Flow 7).

1. **`MainFrame.optimize()`**:
   - If no intake is loaded yet, it does nothing.
   - Increases `optimizeRequest` and remembers the new value (Flow 22).
   - Makes **copies** of the catalog and the selected courses, so changes you make while it works can't disturb it.
   - Starts a background job:

2. **[background] `TimetableService.optimize(catalog, selection)`**:
   - **If no course is selected:** returns an empty timetable straight away.
   - Otherwise it picks out the lab/theory parts and slots of **only the selected courses** and gives them to the optimizer: **`new TimetableOptimizer(...).optimize(...)`**. The limit is "stop after 50,000 search steps".
   - **No database question is asked here.** Everything is already in memory, which is why it's fast.
   - How the optimizer works is Flow 6.

3. **`done()`** inside `MainFrame.optimize()` (on the EDT):
   - **If `optimizeRequest` changed** in the meantime (you clicked something else), the result is thrown away.
   - Takes the **best** timetable (`result.timetable()`) and makes it the current timetable.
   - Remembers it as the **optimized version**, which is what Reset goes back to.
   - Saves it in the undo history: right after loading an intake, the history is **started over** with it (**`TimetableEditHistory.reset()`**). Otherwise it's **added** (**`TimetableEditHistory.push()`**), so Undo can go back to before.
   - **`refresh()`** updates the whole screen (Flow 19).
   - Shows a message (Flow 20):
     - no courses selected → blue: "Select courses on the left to build your timetable."
     - clash-free → green: "Optimal timetable: 6 course(s) over 4 day(s), 30 min of gaps, 09:00–14:00." The numbers come from the timetable's `ScheduleMetrics`, and the times are formatted by **`UIUtils.formatTime()`**.
     - no clash-free timetable possible → red: "No clash-free timetable exists for this selection; clashing classes are shown in red." It may add "N class(es) have no slot and could not be placed."
   - If the background job crashed: red "Optimization failed: (reason)". **`MainFrame.rootMessage()`** digs out the real underlying reason from the error.

## Flow 6: How the optimizer finds the best timetable

`src/scheduling/TimetableOptimizer.java`. This runs **[background]** inside Flow 5 and Flow 11.

**The goal.** For every class you need (for example "Calculus lecture 1", "Calculus lecture 2", "Programming lab"), pick exactly one real slot, so that nothing overlaps, each course stays in one section, and the timetable is as compact as possible.

1. **`TimetableOptimizer.optimize()`** starts things off:
   - **`buildTasks()`** turns lab/theory parts into a to-do list of **tasks**, one task per class you need. "Calculus: 2 lectures of 90 minutes" becomes two tasks: Calculus-lecture-#1 and Calculus-lecture-#2. "Programming: 1 lab" becomes one task.
   - It sorts the slots into a lookup table (a `HashMap`): "for this lab/theory part, these are the possible slots".
   - It creates a **`Search`**, the optimizer's scratch paper. That holds the tasks, the lookup table, the choices made so far (an array with one cell per task), which slots are already used (a `HashSet`), how many steps it has taken, and the best timetable found.
   - It calls **`Search.recurse()`** to start searching.

2. **`Search.recurse()`** is **one step of the search**. It calls itself again and again, going deeper each time one more task is placed. That's what "recursion" means: a function calling itself.
   - **Counts the step.** After 50,000 steps it stops everything, so the program can never hang.
   - **Are all tasks placed?** If yes, it has found a complete, clash-free timetable, so **`recordComplete()`** keeps it if it beats the best so far, and the search goes back to look for others.
   - **Find the hardest remaining task.** For every task not yet placed, **`compatibleFor(task)`** lists the slots that are still allowed (step 3). Then:
     - If **any** task has **zero** allowed slots left, the current partial timetable can never be completed, so it **gives up on this path immediately** and goes back. This is called "forward checking", and it's the main reason the search is fast.
     - Otherwise it picks the task with the **fewest** allowed slots. Doing the hardest one first finds dead ends early, when giving up saves the most work.
   - **Try its slots, earliest first.** It sorts that task's allowed slots by start time (ties are broken by day name, alphabetically). For each one:
     1. **Choose:** put it in the timetable and mark it used.
     2. **Go deeper:** call `recurse()` again to place the next task.
     3. **Undo the choice:** take it back out, so the next slot can be tried. This is called "backtracking".
     4. If the 50,000-step limit was hit somewhere deeper, stop.

3. **`Search.compatibleFor(task)`** answers **"which slots could fill this task right now?"** It starts with all slots for the task's lab/theory part and throws away any that:
   - are already used for another task,
   - belong to a **different section** than the other already-placed classes of the same course (**one course, one section**),
   - break the **ordering rule**. Lecture #1 and lecture #2 of the same course are interchangeable, so "Monday for #1 and Wednesday for #2" is the same timetable as "Wednesday for #1 and Monday for #2". To avoid checking both, a later occurrence must always use a slot with a **higher id number** than an earlier one. This roughly halves the work.
   - and, finally, are rejected by **`ConstraintValidator.isCompatible()`** (step 4).

4. **`ConstraintValidator.isCompatible(slot, chosenSoFar, yourSemester)`** (`src/scheduling/ConstraintValidator.java`) answers **"is this slot allowed next to what's already chosen?"**
   - **`isValidSlot()`** checks the slot on its own. It must not be from a semester **higher** than yours. It must start at or after 09:00 and end by 20:00. Its start must be before its end. Its length must be positive, a multiple of 30 minutes, and exactly what its lab/theory part asks for. Start and end must be on :00 or :30.
   - It must **not overlap** any class already chosen. **`ConflictDetector.overlaps()`** checks whether two classes are on the same day and each starts before the other ends.

5. **`Search.recordComplete()`** runs when a complete timetable is found:
   - Turns the choices into a list of `TimetableItem`s.
   - Gives it a score with **`ScheduleScorer.score()`** (step 6).
   - If the score is **lower** than the best so far (or it's the first one), it becomes the new best. Otherwise it's forgotten.

6. **`ScheduleScorer.score(items)`** (`src/scheduling/ScheduleScorer.java`) calculates **how good a timetable is. Lower is better.**
   - It counts the **different days** with classes.
   - For each day, it sorts that day's classes and adds up the **waiting time between them** (the gaps).
   - For every class starting **after 15:00**, it adds the minutes after 15:00 as a "late penalty".
   - It finds the week's **earliest start** and **latest end**.
   - **Score = 10,000 × days + 100 × gap minutes + 20 × late minutes + 2 × (minutes from 09:00 to the earliest start) + 1 × (minutes from 09:00 to the latest end).**
   - So **one extra day costs as much as 100 minutes of gaps**. The program cares most about fewer days, then fewer gaps, then avoiding late afternoons, then starting and finishing early.
   - Example: 2 days with one 30-minute gap, ending at 14:00, scores 20,000 + 3,000 + 300 = **23,300**. 3 days with no gaps, ending at 12:00, scores 30,000 + 180 = **30,180**. The first is better.

7. **Back in `TimetableOptimizer.optimize()`**, after the search:
   - **If at least one clash-free timetable was found:** the best one is returned, marked "clash-free".
   - **If none was found:** **`bestEffort()`** builds one anyway:
     - It handles tasks with the fewest possible slots first.
     - For each task, it tries every allowed slot (unused, same section as the course's earlier choices) and calculates a cost: **1,000,000 per clash** (overlaps with already-placed classes) **plus the normal score**. It picks the cheapest. So it prefers fewer clashes first, then compactness.
     - It never goes back to change an earlier choice. That makes it quick, but not guaranteed to be the best possible.
     - Tasks with no slot at all stay unplaced.
     - The result is returned marked "not clash-free", with the explanation message.

**Is the answer really the best?** If the search finished within 50,000 steps, it has looked at every valid combination, so yes: it's the timetable with the lowest score. "Best" always means "best by the score formula above".

## Flow 7: Clicking a course card (select or deselect a course)

1. **`CourseCard`'s mouse handling** (`src/ui/components/CourseCard.java`):
   - **`mousePressed`** remembers where you pressed and whether it was on the drag handle `≡` (the rightmost 30 pixels, checked by **`onHandle()`**).
   - **`mouseReleased`** decides whether it was a **click**: you pressed **not** on the handle, moved at most 4 pixels, and released inside the card. If so, it calls the card's click function, which is **`CourseSelectionPanel.toggle()`**.

2. **`CourseSelectionPanel.toggle(card)`**:
   - If the course was selected, it's removed from the left panel's list of selected courses. If it wasn't, it's added.
   - **`CourseCard.setSelected()`** redraws the card: blue with a stripe when selected, plain when not.
   - **`CourseSelectionPanel.updateStatus()`** updates the line at the bottom: "6 course(s) selected · 18 credit hours" (green), or "No courses selected".
   - **`CourseSelectionPanel.fireSelection()`** tells the main window "the selection changed", passing a copy of the selected course ids.

3. **The selection listener in `MainFrame`** (set up in `wire()`) stores the new selection and calls **`MainFrame.optimize()`**. Everything from Flow 5 step 1 onwards happens.

**Important:** clicking a card **re-runs the optimizer**, which replaces your current timetable, including any manual drags, with the best one for the new selection. Undo brings the old one back.

## Flow 8: The "Select all core" button

1. **`CourseSelectionPanel.selectCompulsory()`** adds **every core course** of the intake to the selection. Already-selected electives stay selected.
2. Every card is redrawn to match (**`CourseCard.setSelected()`**), the status line is updated (**`updateStatus()`**), and **`fireSelection()`** tells the main window.
3. **`MainFrame.optimize()`** runs (Flow 5 from step 1).

## Flow 9: The "Clear" button

1. **`CourseSelectionPanel.clearSelection()`**: if nothing is selected, it does nothing. Otherwise it empties the selection, un-highlights every card, updates the status line to "No courses selected" and calls **`fireSelection()`**.
2. **`MainFrame.optimize()`** runs with no courses, so **`TimetableService.optimize()`** returns an empty timetable. The grid becomes empty and the blue message "Select courses on the left to build your timetable." appears. This also goes into the undo history, so Undo brings your courses back.

## Flow 10: Typing in the search box

1. Every time the text changes (a letter typed or deleted), the search box's listener calls **`CourseSelectionPanel.rebuildCards()`**.
2. **`rebuildCards()`** removes all cards from the list and puts back only those whose **title or code contains the typed text** (upper and lower case don't matter), still grouped into CORE, ELECTIVE and EARLIER SEMESTER n. If none match, it shows "No course matches your search."
3. **Nothing else changes.** The selection, timetable and optimizer are untouched. Searching only hides cards from view. While the box is empty, **`PlaceholderField.paintComponent()`** draws the grey hint "Search courses…".

## Flow 11: The "Optimize" button

1. The button is only clickable when an intake is loaded **and** at least one course is selected. **`refresh()`** switches it on and off.
2. Clicking it calls **`MainFrame.optimize()`**. Exactly Flow 5 from step 1 happens. The new timetable is **added** to the undo history.
3. Use this when you've dragged things around or removed courses and want the program to rearrange everything optimally again.

## Flow 12: Dragging a course card onto the timetable

**What you do:** press on the `≡` handle at the right end of a course card, hold, move the mouse onto the grid, and release on a highlighted slot.

1. **Starting the drag. `CourseCard`'s `mouseDragged`:** if you pressed on the handle and moved more than 3 pixels, the drag starts:
   - **`CourseCard.snapshot()`** takes a picture of the card, which follows the mouse.
   - **`PayloadTransferHandler.exportAsDrag()`** starts Swing's drag-and-drop. The card's **`PayloadTransferHandler`** asks for the payload: **`DragPayload.course(courseId).encode()`**, which gives text like `timetable-drag:COURSE:17:0:0`. **`PayloadTransferHandler.createTransferable()`** wraps that text for Swing.

2. **Entering the grid. `TimetableGrid.DropListener.dragEnter()`** (`src/ui/TimetableGrid.java`):
   - **`TimetableGrid.read()`** gets the text and **`DragPayload.decode()`** turns it back into a payload. If the text isn't one of ours (for example text dragged from another program), the drag is refused.
   - Remembers what's being dragged (`activeDrag`), works out which slot is under the mouse (**`slotAt()`**, step 3), and calls `repaint()`.
   - While painting, **`TimetableGrid.offeredSlots()`** lists **every slot of the dragged course that isn't already on your timetable**, from all sections. **`TimetableGrid.paintComponent()`** draws each as a **teal dashed box** labelled e.g. "Theory · 09:00–10:30". These are the only places you can drop.

3. **Moving over the grid. `DropListener.dragOver()`** runs every time the mouse moves:
   - **`TimetableGrid.slotAt(point)`** turns the mouse position into a day (from the height: which row) and a time (from the width: which half-hour column). It then looks for a slot of the dragged course on that day that covers that time. If several match, it prefers one not already on the timetable, then the one whose start is closest to the mouse.
   - If the slot under the mouse changed, the grid is redrawn and that slot is shown **filled and with a solid outline**.

4. **Leaving the grid without dropping. `DropListener.dragExit()`** → **`TimetableGrid.clearDrag()`** forgets the drag and removes the highlights. Releasing anywhere outside the grid does nothing.

5. **Dropping. `DropListener.drop()`**:
   - Reads the payload again, accepts the drop, finds the slot under the mouse (**`slotAt()`**), and calls the drop handler, which is **`MainFrame.handleDrop(payload, slot)`**.
   - Tells Swing whether the drop changed anything (**`dropComplete()`**), then **`clearDrag()`** removes the highlights.

6. **`MainFrame.handleDrop(payload, target)`** (`src/ui/MainFrame.java`) decides what happens:
   - **No intake loaded** → nothing.
   - **Dropped where the course isn't offered** (`target` is nothing) → amber message: "Calculus is not offered at that time. Drop it on one of the highlighted slots." Nothing changes.
   - **Otherwise** it's a COURSE payload, so it calls **`PlacementService.placeCourse(currentTimetable, catalog, target)`**:

7. **`PlacementService.placeCourse()`** (`src/service/PlacementService.java`) checks, in order:
   1. **Is that exact class already on your timetable?** → refused: "Calculus is already scheduled in that slot."
   2. **Does the slot belong to a known lab/theory part?** If not → refused: "That slot has no lab/theory part for Calculus." (A safety check. This shouldn't happen with correct data.)
   3. **Is the course already in that slot's section?** → refused: "Calculus in FA24-BCS-A meets at fixed times; drop it on another section's slot to switch sections." Within one section the times are fixed, so there's nothing to move.
   4. **Otherwise** → **`PlacementService.switchSection()`**, with the message start "Switched Calculus to FA24-BCS-B" (if the course was already on your timetable) or "Added Calculus (FA24-BCS-B)" (if it wasn't).

8. **`PlacementService.switchSection()`** **moves the whole course to the target's section**:
   - Removes **all** of that course's classes from the timetable.
   - **`PlacementService.sections()`** groups the course's slots by section name (in a `HashMap`), and the target's section is picked.
   - For each lab/theory part of the course (e.g. "2 lectures", "1 lab"), it takes that section's classes of that part: **the slot you dropped on first**, then the others in weekday and time order (**`TeachingDay.indexOf()`** puts Monday first), as many as the part needs. It numbers them 1, 2, ….
   - Adds them to a new timetable.
   - Builds the message, e.g. "Switched Calculus to FA24-BCS-B: Mon 09:00–10:30, Wed 09:00–10:30." **`shortDay()`** turns "MONDAY" into "Mon".
   - **`ClashAnalyzer.clashesWith()`** checks whether the new classes overlap any **other** course. If so, it adds "Clashes with Programming, Physics." and marks the result as a clash. **The drop is still allowed.** You decide whether you accept a clash.

9. **Back in `MainFrame.handleDrop()`**:
   - If it was refused: show the reason in amber. Nothing changes.
   - If it worked:
     - The new timetable becomes the current one.
     - **If the course wasn't selected before** (you dragged an unselected card), it's now added to the selection, and **`CourseSelectionPanel.setSelectedSilently()`** turns its card blue **without** starting the optimizer. "Silently" means the left panel doesn't report the change back, because the main window already knows.
     - The new state is saved in the undo history (**`TimetableEditHistory.push()`**).
     - **`refresh()`** (Flow 19).
     - The message shows in **green**, or **red** if the drop created a clash.

**Important:** dropping does **not** re-run the optimizer. Your manual choice is kept exactly as you made it.

## Flow 13: Dragging a row from the course list onto the timetable

**What you do:** press on a row in the table under the grid (a "Selected" row or an "Other Option" row), drag it onto the grid, and release on a highlighted slot.

1. The table has dragging switched on. When you start dragging, its **`PayloadTransferHandler`** asks **`CourseListPanel.selectedPayload()`** for the payload:
   - For a heading row ("SELECTED COURSES", "AVAILABLE OPTIONS") or a hint row, it gives nothing, so **no drag happens**.
   - For a course row, it gives **`DragPayload.course(courseId)`**, the same kind of payload as a course card.
2. From here everything is **exactly Flow 12, from step 2**: the grid highlights all of that course's offered slots, and dropping calls `MainFrame.handleDrop()` → `PlacementService.placeCourse()` → `switchSection()`.
3. Typical use: drag an **"Other Option"** row onto its highlighted slot to switch that course to the other section.

## Flow 14: Dragging a class block that is already on the timetable

**What you do:** press on a coloured block in the grid, drag it, and release on a highlighted slot.

1. **`TimetableGrid`'s `mousePressed`:** **`TimetableGrid.itemAt()`** finds which block is under the mouse. It uses **`computeLayout()`**, which works out every block's rectangle (see Flow 19). The block is remembered as `pressedItem`.
2. **`mouseDragged`:** once you've moved more than 4 pixels:
   - The block is remembered as `draggedItem`. That makes it draw **faded** (35% visible) while dragging.
   - **`TimetableGrid.blockImage()`** paints a picture of the block to follow the mouse.
   - The grid's own **`PayloadTransferHandler`** starts the drag with **`DragPayload.session(item)`**, text like `timetable-drag:SESSION:17:42:1`, meaning "course 17, lab/theory part 42, occurrence 1".
3. **Over the grid:** the same as Flow 12 steps 2 to 4, with two differences:
   - **`offeredSlots()`** only highlights slots of the **same lab/theory part**. Dragging a lecture shows lecture slots, dragging a lab shows lab slots.
   - **`slotAt()`** prefers slots of the same lab/theory part.
4. **Dropping:** **`MainFrame.handleDrop()`** sees a SESSION payload:
   - It looks for that exact block on the current timetable with **`DragPayload.matches()`**. If it's gone (it changed while you were dragging) → amber: "That class is no longer on the timetable."
   - Otherwise it calls **`PlacementService.moveItem()`**. That checks the slot belongs to the same course ("Calculus is not offered at that time." if not) and that the block is still there, then hands over to **`placeCourse()`**. From here it's Flow 12 steps 7 to 9.
   - **Result:** moving one lecture moves **the whole course** to the slot's section, because a student takes all of a course's classes from one section.
5. **When the drag ends** (dropped anywhere, or cancelled), **`PayloadTransferHandler.exportDone()`** runs the grid's clean-up: the faded block becomes normal again.

## Flow 15: Clicking the bin icon to remove a course

**What you do:** click the bin icon in the first column of a "Selected" row in the course list.

1. **Hovering first.** **`CourseListPanel`'s `mouseMoved`** calls **`deletableRowAt()`**, which checks whether the mouse is over the bin column of a row of type PLACED (a placed class) or UNPLACED (a selected course with no class). If so, **`setHoverDeleteRow()`** changes the mouse pointer to a hand and redraws that cell, so the **`TrashIcon`** turns red.
2. **Clicking.** **`CourseListPanel`'s `mouseClicked`** checks the same thing with **`deletableRowAt()`** and, if it's a bin cell, calls the remove listener with the course id. That's **`MainFrame.removeCourse(courseId)`**.
3. **`MainFrame.removeCourse(courseId)`**:
   - If no intake is loaded, or the course isn't selected, it does nothing.
   - Increases `optimizeRequest`, so an optimizer job still running can't put the course back (Flow 22).
   - Builds a new timetable with **all classes of that course removed**. Everything else stays exactly where it was, including manual changes.
   - Removes the course from the selection, and **`CourseSelectionPanel.setSelectedSilently()`** un-highlights its card without starting the optimizer.
   - Saves the new state in the undo history (**`push()`**).
   - **`refresh()`** (Flow 19).
   - Blue message: "Calculus removed from the timetable. Press Undo (Ctrl+Z) to bring it back."
4. **The optimizer isn't re-run.** If you want the remaining courses rearranged, click **Optimize**.

## Flow 16: Undo (button or Ctrl+Z)

1. The **Undo** button, or **Ctrl+Z** (set up by `MainFrame.bind()`), calls **`MainFrame.undo()`**.
2. **`TimetableEditHistory.undo()`**: if there's nothing to go back to (**`canUndo()`** is false, i.e. you're at the first saved version), it gives nothing and nothing happens. Otherwise it moves the current version onto the **redo stack**, pops the previous version off the **undo stack**, and gives it back.
3. **`MainFrame.restore(snapshot, "Undone.")`**:
   - Increases `optimizeRequest`, so an optimizer job still running is ignored when it finishes.
   - The snapshot's timetable becomes the current timetable.
   - The snapshot's selected courses become the selection. **`CourseSelectionPanel.setSelectedSilently()`** updates the cards **without** starting the optimizer.
   - **`refresh()`** (Flow 19).
   - Blue message: "Undone."

**What can be undone:** every optimize result, every successful drop, every bin-icon removal, and every Reset. Card clicks are undone too, because each card click produces an optimize result. Undo restores the **timetable and the selected courses together**.

## Flow 17: Redo (button or Ctrl+Y)

1. **`MainFrame.redo()`** → **`TimetableEditHistory.redo()`**: if you haven't undone anything (**`canRedo()`** is false), nothing happens. Otherwise it moves the current version onto the undo stack and pops the next version off the redo stack.
2. **`MainFrame.restore(snapshot, "Redone.")`**, as in Flow 16 step 3, with the message "Redone."

**Note:** if you undo and then make a **new** change, the versions you could have redone are thrown away (**`TimetableEditHistory.push()`** empties the redo stack). That's how undo works in most programs.

## Flow 18: The "Reset" button

1. The button is only clickable once the optimizer has produced a timetable for this intake.
2. **`MainFrame.reset()`** takes the **last optimizer result** (`optimizedSnapshot`), **adds it to the undo history** (**`push()`**, so you can undo the Reset), and calls **`MainFrame.restore(it, "Back to the optimized timetable.")`** (Flow 16 step 3).
3. **Result:** all manual drags and removals since the last optimization are gone, and the selection goes back to what it was at that optimization.

## Flow 19: The refresh that happens after every change

**`MainFrame.refresh()`** runs at the end of almost every flow. It **recalculates everything shown from the current state and tells every part of the screen what to display**, so all parts always agree.

1. **Find clashes.** **`ClashAnalyzer.findClashes(items)`** compares every pair of classes in the timetable with **`ConflictDetector.overlaps()`**. It produces a `HashMap` of "this class clashes with these classes", recorded both ways (A clashes with B, and B with A).

2. **Update the grid.** **`TimetableGrid.setData(catalog, items, clashing)`** stores the classes and which of them clash, then repaints. **`setEmptyMessage()`** sets the text shown when the grid is empty ("Choose a session and intake year to load courses." if no intake, else "Select courses on the left to build your timetable."). When the grid paints itself:
   - **`paintGridLines()`** draws the day names (shading every other row), a line every half hour (stronger on the hour), and the hour labels across the top. The size of every column and row is recalculated from the grid's current size (**`slotWidth()`**, **`rowHeight()`**, **`xFor()`**, **`slotRect()`**). The grid is inside a plain `JScrollPane`, which stretches it to fill the space; only when the window is too small for a readable grid does it keep its minimum size, and then the standard scroll bars appear.
   - **`computeLayout()`** decides each block's rectangle. Classes that overlap are split into "lanes" (each gets part of the row's height, stacked) so you can see and grab both.
   - **`paintBlock()`** draws each class: **blue** for lectures, **purple** for labs, **red** with a light-red border for clashes. Inside it writes the course title, the teacher, "section · time", and "CLASH" for clashes, as many lines as fit.

3. **Find other options.** **`PlacementService.availableOptions(timetable, catalog, selected)`**: for each selected course, it looks at every **other** section of that course and asks whether **all** of that section's classes avoid **every other course's** classes. The sections that fit are collected and sorted (by course, section, lectures before labs, weekday, time).

4. **Update the course list.** **`CourseListPanel.setData(catalog, timetable, selected, clashes, options)`** rebuilds the table rows:
   - A heading row: "SELECTED COURSES · 6 course(s), 14 class(es)", with "· 2 class(es) clashing" added if there are clashes.
   - If nothing is selected, a hint row: "No courses selected yet. Click a course card or drag it onto the timetable."
   - For each selected course (in the left panel's order): if it has no class on the timetable, one row with "-" for type, day and time. Otherwise one row per class, lectures before labs, then by day and time. All have the status **"Selected"** and a **bin icon**. Clashing rows get a **dark red** background.
   - A heading row: "AVAILABLE OPTIONS · N clash-free class(es) in other sections, not chosen because the optimizer preferred earlier, more compact (left-aligned) slots".
   - If there are none, a hint row: "No other section fits the selected courses without a clash."
   - One row per option with status **"Other Option"**, in dimmer colours.
   - The table is then redrawn: **`RowRenderer`** colours each cell, **`ListTable.paintComponent()`** draws heading and hint rows across the full width, **`TrashIcon.paintIcon()`** draws the bin, and **`CourseListPanel.doLayout()`** gives each column its share of the width.

5. **Update the teachers on the cards.** **`MainFrame.teachers()`** works out, for every course, the teacher of its **placed lecture** (or lab, if it has only a lab), or the "main" teacher (**`CourseCatalog.primaryTeacher()`**) if it isn't placed. **`CourseSelectionPanel.setTeachers()`** → **`CourseCard.setTeacher()`** shows that name on each card.

6. **Update the summary line** at the top right, through **`TimetablePanel.setSummary()`**, e.g. "6 course(s)  |  18 credit hours  |  4 day(s)  |  no clashes". It's shown in light red when there are clashes ("…  |  2 clashing class(es)").

7. **Switch buttons on or off:**
   - **Undo:** only if there's something to undo (**`TimetableEditHistory.canUndo()`**).
   - **Redo:** only if there's something to redo (**`canRedo()`**).
   - **Reset:** only if an optimizer result exists.
   - **Optimize:** only if an intake is loaded and at least one course is selected.

## Flow 20: Messages in the notification bar

1. **`MainFrame.showMessage(text, kind)`** → **`NotificationComponent.show(text, kind)`** stores the text and its kind, sets a tooltip (hover to read a long message in full), and **restarts a 6-second timer**.
2. **`NotificationComponent.paintComponent()`** draws a rounded bar in the kind's colour:
   - **SUCCESS, green:** something worked ("Optimal timetable: …", "Switched …").
   - **INFO, blue:** neutral ("Undone.", "… removed from the timetable …").
   - **WARNING, amber:** your action was refused ("… is not offered at that time …").
   - **ERROR, red:** a problem ("No clash-free timetable exists …", "Could not load courses …", a drop that created a clash).
   Long text is shortened with "…" (**`UIUtils.ellipsize()`**).
3. After 6 seconds with no new message, the timer calls **`NotificationComponent.clear()`** and the bar empties. The bar **keeps its height** even when empty, so the grid never jumps up and down.

## Flow 21: Moving the mouse around (hover effects)

None of these change any data. They only change how things look.

- **Over a course card:** the card lightens (`mouseEntered`/`mouseExited` in `CourseCard`). Over the `≡` handle, the pointer becomes a "move" cross and the handle brightens. Elsewhere on the card it's a hand.
- **Over a class block on the grid:** `TimetableGrid`'s `mouseMoved` uses **`itemAt()`** and shows the "move" pointer.
- **Over a bin icon:** a hand pointer, and the bin turns red (Flow 15 step 1).
- **Over a button:** it lightens (**`CustomButton.paintComponent()`**). Disabled buttons are drawn dimmed.
- **Resting on a card, a list cell or the message bar:** a tooltip shows the full text.

## Flow 22: Doing things quickly, one after another (outdated results)

**The problem.** Database loading and optimizing run in the background and take a moment. If you do something else in that moment, an **old** job might finish **after** a newer one, and its outdated result would overwrite what you actually want.

**The solution: two counters in `MainFrame`.**
- `catalogRequest` goes up by 1 every time **`loadCatalog()`** starts.
- `optimizeRequest` goes up by 1 every time **`optimize()`**, **`loadCatalog()`**, **`restore()`** (Undo, Redo, Reset) or **`removeCourse()`** runs.

Each background job **writes down the counter's value when it starts**. In its `done()` function it compares: if the counter has changed since, something newer has happened, so **the result is thrown away**.

**Examples:**
- You click three course cards quickly. Three optimizations start, with numbers 5, 6 and 7. Only number 7 is used. The results of 5 and 6 are ignored.
- You switch from FA24 to FA25 while FA24 is still loading. The FA24 result is ignored.
- You click a card (an optimization starts) and immediately press Undo. Undo raises the counter, so the late optimization result doesn't overwrite your undo.

## Flow 23: Closing the program

1. You close the window (the X in the corner).
2. Because the window was set up with "exit on close" (in the `MainFrame` constructor), the whole program ends.
3. **Nothing is saved.** The app only ever reads the database. There are no open database connections to close: each query already closed its own connection right after it finished.

---

# Part 3: Quick reference

## 3.1 Every function and which flows use it

### Starting up and the database

| Function | What it does | Flows |
|---|---|---|
| `Main.main()` | Program entry point. Starts everything on the EDT. | 2 |
| `Main.fail()` | Prints the error, shows a "Database Error" pop-up, ends the program. | 2 |
| `Theme.apply()` | Sets the dark colours and fonts for all standard Swing parts. | 2 |
| `DatabaseConfig.load()` | Reads the user and password from `database.properties`. | 2 |
| `DatabaseConfig.valueOf()` | The text after `=` on one line of `database.properties`. | 2 |
| `DatabaseConnection.getConnection()` | Opens a new connection to MySQL. | 2, 3, 4 |
| `IntakeDAO.findAll()` | SQL: all intakes. | 3 |
| `CourseDAO.findCourses()` | SQL: this semester's courses. | 4 |
| `CourseDAO.findEarlierCourses()` | SQL: lower-semester courses taught this term. | 4 |
| `CourseDAO.findLabTheory()` | SQL: each course's lab and theory parts. | 4 |
| `TimetableSlotDAO.findSlots()` | SQL: all real classes the student could attend. | 4 |
| `SqlUtil.placeholders()` | Builds `?,?,?` for an `IN (...)` list. | 4 |
| `DatabaseRepository.*` | Passes each request on to the right DAO. | 3, 4 |

### Backend logic

| Function | What it does | Flows |
|---|---|---|
| `TimetableService.getIntakes()` | Returns all intakes. | 3 |
| `TimetableService.loadCatalog()` | Runs the 4 queries and cleans the results into a `CourseCatalog`. | 4 |
| `TimetableService.withoutDuplicateSections()` | Removes sections that are exact copies (combined classes). | 4 |
| `TimetableService.optimize()` | Picks the selected courses' data and runs the optimizer. | 5, 7, 8, 9, 11 |
| `TimetableOptimizer.optimize()` | Builds tasks, runs the search, falls back to best effort. | 6 |
| `TimetableOptimizer.buildTasks()` | One task per class needed. | 6 |
| `Search.recurse()` | One search step: pick the hardest task, try its options, go deeper, undo. | 6 |
| `Search.compatibleFor()` | Lists slots still allowed for a task. | 6 |
| `Search.recordComplete()` | Keeps a complete timetable if it is the best so far. | 6 |
| `TimetableOptimizer.bestEffort()` | Builds the timetable with the fewest clashes when none is clash-free. | 6 |
| `ConstraintValidator.isCompatible()` | Is this slot valid and free of clashes with what's chosen? | 6 |
| `ConstraintValidator.isValidSlot()` | Is this slot valid on its own? | 6 |
| `ConflictDetector.overlaps()` | Same day and overlapping times? | 6, 12, 19 |
| `ScheduleScorer.score()` | Calculates the score (lower is better). | 6, 12, 13, 14 |
| `ClashAnalyzer.findClashes()` | Finds every clashing pair in the timetable. | 19 |
| `ClashAnalyzer.clashesWith()` | Finds what one class clashes with. | 12, 13, 14 |
| `PlacementService.placeCourse()` | Handles dropping a course on a slot (checks, then switch). | 12, 13, 14 |
| `PlacementService.moveItem()` | Handles dropping a class block on a slot. | 14 |
| `PlacementService.switchSection()` | Moves a whole course to another section and builds the message. | 12, 13, 14 |
| `PlacementService.availableOptions()` | Finds "Other Option" classes. | 19 |
| `PlacementService.sections()` / `shortDay()` | Group a course's slots by section / "Mon". | 12, 19 |
| `TimetableEditHistory.reset()` | Starts the undo history over. | 3, 4, 5 |
| `TimetableEditHistory.push()` | Saves a new version on the undo stack (empties the redo stack). | 5, 11, 12, 15, 18 |
| `TimetableEditHistory.undo()` / `redo()` | Steps back / forward. | 16, 17 |
| `TimetableEditHistory.canUndo()` / `canRedo()` | Is there a version to go to? | 16, 17, 19 |
| `CourseCatalog.primaryTeacher()` | The course's main teacher. | 4, 19 |
| `Course.fromEarlierSemester()` | Is this a course of an earlier semester? | 4 |
| `ArrayList` / `HashMap` / `HashSet` / `Stack` | The project's own data structures (see [DSA.md](DSA.md)). | everywhere |

### The window

| Function | What it does | Flows |
|---|---|---|
| `MainFrame` constructor | Builds the window, connects everything, starts loading intakes. | 3 |
| `MainFrame.wire()` / `bind()` | Connects events to handler functions / sets keyboard shortcuts. | 3 |
| `MainFrame.showMaximized()` | Shows the window full-screen. | 2 |
| `MainFrame.loadIntakes()` | Background job: get the intakes. | 3 |
| `MainFrame.loadCatalog()` | Clears the screen, background job: load an intake, start with no course selected. | 4 |
| `MainFrame.optimize()` | Background job: run the optimizer, use the best result. | 5, 7, 8, 9, 11 |
| `MainFrame.handleDrop()` | Decides what a drop does and applies it. | 12, 13, 14 |
| `MainFrame.removeCourse()` | Removes a course's classes and deselects it. | 15 |
| `MainFrame.undo()` / `redo()` / `reset()` | Undo / redo / back to the optimizer result. | 16, 17, 18 |
| `MainFrame.restore()` | Makes a saved version the current state. | 16, 17, 18 |
| `MainFrame.refresh()` | Recalculates and redraws everything. | almost all |
| `MainFrame.teachers()` | Which teacher to show on each card. | 19 |
| `MainFrame.showMessage()` / `rootMessage()` | Shows a message / finds the real error reason. | 5, 12, 15, 16 |
| `CourseSelectionPanel.setIntakes()` | Fills the Year dropdown. | 3 |
| `CourseSelectionPanel.intakeChanged()` | Finds the intake for the chosen session and year. | 3, 4 |
| `Intake.season()` | "FA…" → Fall, "SP…" → Spring. | 3, 4 |
| `CourseSelectionPanel.showLoading()` | Replaces the cards with a message. | 4 |
| `CourseSelectionPanel.setCatalog()` | Creates the course cards. | 4 |
| `CourseSelectionPanel.rebuildCards()` | Shows matching cards in groups. | 4, 10 |
| `CourseSelectionPanel.toggle()` | Selects or deselects a course. | 7 |
| `CourseSelectionPanel.selectCompulsory()` / `clearSelection()` | The two buttons. | 8, 9 |
| `CourseSelectionPanel.fireSelection()` | Tells the main window the selection changed. | 7, 8, 9 |
| `CourseSelectionPanel.setSelectedSilently()` | Updates the cards without triggering the optimizer. | 12, 15, 16, 17, 18 |
| `CourseSelectionPanel.updateStatus()` | "N course(s) selected · M credit hours". | 7, 8, 9 |
| `CourseSelectionPanel.setTeachers()` | Updates the teacher shown on cards. | 19 |
| `CourseCard` mouse functions / `onHandle()` | Tell a click from a drag. | 7, 12, 21 |
| `CourseCard.snapshot()` | Picture of the card for dragging. | 12 |
| `CourseCard.setSelected()` / `setTeacher()` | Redraw as selected / change the teacher text. | 7, 19 |
| `TimetableGrid.setData()` / `setEmptyMessage()` | Gives the grid its classes and empty text. | 19 |
| `TimetableGrid.computeLayout()` | Works out each block's rectangle (lanes for clashes). | 14, 19 |
| `TimetableGrid.itemAt()` | Which block is under the mouse. | 14, 21 |
| `TimetableGrid.offeredSlots()` | Slots to highlight while dragging. | 12, 13, 14 |
| `TimetableGrid.slotAt()` | Which slot is under the mouse while dragging. | 12, 13, 14 |
| `TimetableGrid.getPreferredSize()` | The grid's readable minimum size; its `JScrollPane` stretches it or scrolls it. | 19 |
| `TimetableGrid.paintComponent()` / `paintGridLines()` / `paintBlock()` | Drawing. | 19 |
| `TimetableGrid.blockImage()` | Picture of a block for dragging. | 14 |
| `TimetableGrid.DropListener.*` | Drag entering, moving, leaving, dropping. | 12, 13, 14 |
| `TimetableGrid.read()` / `clearDrag()` | Read a payload / remove highlights. | 12, 13, 14 |
| `CourseListPanel.setData()` | Rebuilds the table rows. | 19 |
| `CourseListPanel.selectedPayload()` | Payload for dragging a row. | 13 |
| `CourseListPanel.deletableRowAt()` / `setHoverDeleteRow()` | Bin-icon detection and hover. | 15, 21 |
| `CourseListPanel.setRemoveListener()` | Registers what the bin icon does. | 3 |
| `DragPayload.course()` / `session()` / `encode()` / `decode()` / `matches()` | Create, write, read and compare drag payloads. | 12, 13, 14 |
| `PayloadTransferHandler.createTransferable()` / `exportDone()` | Hand the payload to Swing / clean up after a drag. | 12, 13, 14 |
| `TimetablePanel.setSummary()` | The summary line. | 19 |
| `NotificationComponent.show()` / `clear()` | Show a message / empty the bar. | 20 |
| `UIUtils.*` | Colours, fonts, time formatting, shortening text. | everywhere |

## 3.2 Every message the app can show, and what causes it

| Message | Colour | Cause | Flow |
|---|---|---|---|
| "Database Error" pop-up: "Could not read database.properties: …" | pop-up | The settings file is missing (app not started from the project folder) | 2 |
| "Could not load intakes: …" | red | The intake list query failed: MySQL not running, wrong password, database missing, or `lib/*` not on the classpath ("No suitable driver") | 3 |
| "There is no Spring intake for 2027. Choose another session or year." | left panel | No intake for that session and year | 4 |
| "Could not load courses: …" | red | Loading an intake failed (e.g. the database stopped) | 4 |
| "Select courses on the left to build your timetable." | blue | Optimized with no course selected | 5, 9 |
| "Optimal timetable: N course(s) over D day(s), G min of gaps, 09:00–14:00." | green | Clash-free timetable found | 5, 7, 8, 11 |
| "No clash-free timetable exists for this selection; clashing classes are shown in red." | red | Impossible to avoid clashes | 5, 7, 8, 11 |
| "N class(es) have no slot and could not be placed." | red (added) | Some class has no slot at all | 5 |
| "Optimization failed: …" | red | Unexpected error in the optimizer | 5 |
| "X is not offered at that time. Drop it on one of the highlighted slots." | amber | Dropped outside a highlighted slot | 12, 13, 14 |
| "X is already scheduled in that slot." | amber | Dropped on the class it already has | 12, 13, 14 |
| "X in SECTION meets at fixed times; drop it on another section's slot to switch sections." | amber | Dropped on another slot of the same section | 12, 13, 14 |
| "That slot has no lab/theory part for X." | amber | Data problem (shouldn't happen) | 12 |
| "That class is no longer on the timetable." | amber | The dragged block changed during the drag | 14 |
| "Added X (SECTION): Mon 09:00–10:30, …" | green | Dropped an unselected course | 12, 13 |
| "Switched X to SECTION: …" | green | Moved a course to another section | 12, 13, 14 |
| "… Clashes with Y, Z." | red | The drop created a clash (still applied) | 12, 13, 14 |
| "X removed from the timetable. Press Undo (Ctrl+Z) to bring it back." | blue | Bin icon clicked | 15 |
| "Undone." / "Redone." | blue | Undo / Redo | 16, 17 |
| "Back to the optimized timetable." | blue | Reset | 18 |
