# TimeTableClash

A Java desktop app that builds a clash-free, compact weekly timetable for university students.

Pick your courses, and the optimizer searches every combination of sections for the best week: no overlapping classes, as few days and as few idle gaps as possible. If no clash-free week exists, it falls back to the timetable with the fewest clashes and shows them in red.

## Features

- **Optimizer**: exhaustive backtracking search with pruning, so the timetable it returns is provably the best by its score (days used, idle minutes, start and finish times)
- **Drag-and-drop editing**: drag a course or a class onto any free slot of another section; undo and redo every change (Ctrl+Z / Ctrl+Y)
- **Other options**: lists clash-free classes from other sections you could switch to
- **Own data structures**: `ArrayList`, `HashMap`, `HashSet` and `Stack` are implemented in the project; no `java.util` collections are used
- **Administration Portal**: manage programs, intakes, courses, teachers, sections, offerings and class schedules, with conflict checks for teachers and sections
- **Fasha, the course advisor**: an optional chatbot (Google Gemini) that reads the courses and timetable on screen and advises whether to drop, keep or pick a course. It only advises and never changes data

## Tech stack

Java 17+ · Swing · MySQL · JDBC · Google Gemini API

## Run it

You need a JDK (17 or newer) and MySQL.

1. **Create the database** (this deletes an existing `university_timetable` database):
   ```
   mysql -u root -p < sql/schema.sql
   ```
2. **Database login**: create `database.properties` in the project folder:
   ```
   db_user=root
   db_password=your-mysql-password
   ```
3. **Portal login and advisor key**: create `.env` in the project folder:
   ```
   ADMIN_USERNAME=ADMIN
   ADMIN_PASSWORD=choose-a-password
   GEMINI_API_KEY=your-free-google-ai-studio-key   # optional, for Fasha
   ```
4. **Compile and run** (on macOS or Linux, use `:` instead of `;` in the class path):
   ```
   javac -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/main/Main.java
   java -cp "out;lib/*" main.Main
   ```

The database starts empty: open the **Admin** button, sign in, and enter programs, intakes, courses, teachers, sections and classes.

## Project structure

```
src/
  main/            entry point
  ui/              main window, timetable grid, course list, Fasha panel
  ui/admin/        Administration Portal screens
  scheduling/      optimizer, clash detection, scoring
  service/         timetable loading, drag-and-drop placement, undo/redo
  database/        DAOs (SQL)
  datastructures/  own ArrayList, HashMap, HashSet, Stack
  model/           records: Course, TimetableSlot, Timetable, …
  ai/              Gemini client for Fasha
sql/schema.sql     database schema
docs/              full documentation
```

## Documentation

Start with [docs/README.md](docs/README.md). [docs/flows-explained.md](docs/flows-explained.md) walks through every feature step by step, and [docs/optimizer-explained.md](docs/optimizer-explained.md) explains the search.

## Authors

Faseeh Ur Rehman. Fasha was built by Faseeh Ur Rehman and Shaheer Zeb Khan.
