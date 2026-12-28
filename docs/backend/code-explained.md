# Backend code, explained

The important backend code, file by file. The optimizer has its own document, [optimization.md](optimization.md); the data structures are in [../DSA.md](../DSA.md).

## 1. `main/Main.java`: startup

```java
SwingUtilities.invokeLater(new Runnable() {     // run start() on the Swing thread
    public void run() { start(); }
});

private static void start() {
    Theme.apply();
    try {
        DatabaseConfig config = DatabaseConfig.load();
        repository = new DatabaseRepository(new DatabaseConnection(config));
    } catch (IllegalStateException ex) {
        fail(ex.getMessage());            // print, show a dialog, exit(1)
        return;
    }
    new MainFrame(repository).showMaximized();
}
```

- Everything runs on the Swing event thread (`invokeLater`), as Swing requires.
- The database is not contacted here. The first query runs when the window loads the intakes; if MySQL is down, the login is wrong or the driver jar is missing, that query fails and the window shows "Could not load intakes: (reason)" in red.
- `fail` only handles a missing or unreadable `database.properties`.

## 2. `database/DatabaseConfig.java`: where to connect

- `load()` opens `database.properties` in the folder the app is started from and reads two lines with a `BufferedReader`: line 1 is the user, line 2 the password.
- `valueOf(line)` keeps the text after the first `=` and trims it (`db_user=root` → `root`). A missing line gives an empty value.
- If the file cannot be read, `load()` throws `IllegalStateException("Could not read database.properties: …")`, which `Main` shows in the Database Error dialog.
- The URL is a constant: `jdbc:mysql://localhost:3306/university_timetable?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`.

## 3. `database/DatabaseConnection.java`

```java
public Connection getConnection() throws SQLException {
    return DriverManager.getConnection(config.url(), config.user(), config.password());
}
```

A new connection per query. The app makes one query at startup and four each time an intake is chosen, so a connection pool is not needed.

## 4. The DAOs

All three follow one pattern:

```java
try (Connection connection = database.getConnection();
     PreparedStatement statement = connection.prepareStatement(sql)) {
    statement.setLong(1, intake.id());                 // ? parameters: no SQL injection
    try (ResultSet result = statement.executeQuery()) {
        ArrayList<Course> courses = new ArrayList<>();
        while (result.next()) {
            courses.add(new Course(result.getLong("course_id"), …));
        }
        return courses;
    }
}
```

- try-with-resources closes the result set, statement and connection even when an exception is thrown.
- `IntakeDAO.findAll`, `CourseDAO.findCourses / findEarlierCourses / findLabTheory`, `TimetableSlotDAO.findSlots`: the SQL of each is in [database.md](database.md).
- `TimetableSlotDAO.findSlots` builds its SQL from `SELECT_SLOT` (columns and joins) and the `VALID_SLOT` filter, and `mapAll` turns the rows into `TimetableSlot` records.
- An `IN (...)` list of ids gets its `?,?,?` from `SqlUtil.placeholders(n)`; the ids are then bound one by one.

## 5. `data/TimetableRepository.java` and `DatabaseRepository.java`

`TimetableRepository` lists what the service needs (`findIntakes`, `findCourses`, `findEarlierCourses`, `findLabTheory`, `findSlots`). `DatabaseRepository` forwards each call to the matching DAO.

## 6. `service/TimetableService.loadCatalog`: building a `CourseCatalog`

```java
ArrayList<Course> courses = repository.findCourses(intake);
HashSet<Integer> ownCourseIds = …ids of courses…;
for (Course course : repository.findEarlierCourses(intake))
    if (!ownCourseIds.contains(course.id())) courses.add(course);     // repeats / catch-ups

ArrayList<TimetableSlot> slots = withoutDuplicateSections(repository.findSlots(intake, courseIds));
HashSet<Integer> offered = …course ids that have a slot…;
ArrayList<Course> offeredCourses = …courses in offered…;
ArrayList<LabTheory> labTheories = repository.findLabTheory(offeredIds);
return new CourseCatalog(intake, offeredCourses, labTheories, slots);
```

Courses with no slot this term are left out: they cannot be put in a timetable.

### `withoutDuplicateSections`

```java
HashMap<String, ArrayList<TimetableSlot>> sections = …;   // "courseId#sectionName" → its slots, in SQL order
for (ArrayList<TimetableSlot> section : sections.values()) {
    ArrayList<String> classes = …"labTheoryId,day,start,end,teacherId" for each slot…;
    classes.sort(Comparator.naturalOrder());
    String signature = courseId + "|" + String.join(";", classes);
    if (seen.add(signature)) kept.addAll(section);           // first section with this signature wins
}
```

Two sections with the same signature attend the same combined classes. Keeping both would make the optimizer try the same timetable twice under two names.

## 7. Model types worth knowing

### `TimetableSlot`: one real class

`(id, courseId, courseTitle, labTheoryId, sessionType, durationMinutes, teacherId, teacherName, semesterNumber, sectionName, dayOfWeek, startTime, endTime)`, plus `isLab()`. `sectionName` is the plain label (e.g. `FA24-BCS-A`, `FA23-BCS-A G1`); all classes of a course in a student's timetable share it.

### `TimetableItem`

`(slot, occurrence)`, with `courseId()` and `labTheoryId()` read from the slot. `occurrence` says which weekly class of the part it is (1 or 2), so the two theory classes of a course are distinct items.

### `CourseCatalog`: everything for one intake

Holds the intake, courses, lab/theory parts and candidate slots, and builds `HashMap` indexes in its constructor: `course(id)`, `courseOrder(id)`, `labTheory(id)`, `labTheoriesFor(courseId)`, `slotsFor(courseId)`, `courseTitle(id)`. `primaryTeacher(courseId)` picks the teacher with most of the course's classes (theory counts 3, lab 1).

### `Course.earlierSemester`

0 for a course of the intake's current semester; otherwise the semester it belongs to. The left panel groups such courses under "Earlier: semester n".

### `Timetable`

Wraps an `ArrayList<TimetableItem>`. The constructor copies the list in and `items()` copies it out, so a timetable never changes; edits make a new one.

## 8. `service/PlacementService.java`: drag-and-drop edits

### `placeCourse(timetable, catalog, target)`

```java
for (TimetableItem item : items) {
    if (item.slot().id() == target.id())  → rejected "already scheduled in that slot"
    if (same course) { courseWasPlaced = true; sameSection |= same section name; }
}
if (catalog.labTheory(target.labTheoryId()) == null)  → rejected
if (sameSection)  → rejected "meets at fixed times; drop it on another section's slot"
return switchSection(timetable, catalog, target, !courseWasPlaced, "Added …" / "Switched …");
```

### `moveItem(timetable, catalog, source, target)`

Checks the target is a slot of the same course and the source is still in the timetable, then calls `placeCourse`.

### `switchSection(...)`

```java
items = timetable items without this course
section = sections(catalog, courseId).getOrDefault(target.sectionName(), ArrayList.of(target))
for each LabTheory part of the course:
    classes = section slots of this part
    classes.sort(dropped slot first, then by day, then by start time)
    take the first sessionsPerWeek of them as occurrences 1, 2, …
message = action + ": Mon 09:00–10:30, Wed 09:00–10:30, …"
clashing = titles of other courses that the new classes overlap (HashSet, in order)
return new PlacementResult(true, new Timetable(items), message, !clashing.isEmpty(), courseAdded)
```

### `availableOptions(...)`

For each selected course, every section not in use whose classes all fit around the other courses' classes (`fitsAround`). Sorted by course, section, theory first, day, time.

### `sections(catalog, courseId)`

Groups the course's slots by `sectionName` in a `HashMap`, keeping database order.

## 9. `service/TimetableEditHistory.java`: undo/redo

```java
private final Stack<EditSnapshot> undoStack = new Stack<>();
private final Stack<EditSnapshot> redoStack = new Stack<>();
private EditSnapshot current;

public void push(EditSnapshot snapshot) {
    if (current != null) undoStack.push(current);
    redoStack.clear();
    current = snapshot;
}
public EditSnapshot undo() {
    if (!canUndo()) return null;
    redoStack.push(current);
    current = undoStack.pop();
    return current;
}
```

`redo` mirrors `undo`; `reset` empties both stacks. `EditSnapshot` copies the selected-id set when created and `selection()` hands out another copy, so later edits never change a stored snapshot.
