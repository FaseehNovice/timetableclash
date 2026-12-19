# Database

The optimizer reads one MySQL database, `university_timetable`. It never writes to it. The Administration Portal ([../admin-portal.md](../admin-portal.md)) writes to the same database.

## Setting it up

One script, `sql/schema.sql` (the command is also in `commands.txt`):

```powershell
cmd /c '"C:\Program Files\MySQL\MySQL Server 26.10\bin\mysql.exe" -u root -p < sql\schema.sql'
```

It **deletes** the database if it exists, creates it again and creates the 10 tables, empty, with every key and foreign key (offerings and classes point at `sections` through `(intake_id, section_name)`; there are no cascades). There is no data script: all data is entered through the Administration Portal, opened with the **Admin** button in the optimizer. Until an intake exists, the optimizer has nothing to show.

### The data in the database now

`schema.sql` creates no rows; the current database holds data imported once (December 2026) from two public CUI Abbottabad pages:

- **Teachers (106):** the 71 teaching faculty of the Department of Computer Science from the CUI faculty portal (titles "Dr." and "Prof. Dr." kept, "Mr."/"Ms." dropped), the `TBA` placeholder, and 34 teachers who teach BCS classes but are not on that page (visiting faculty, Mathematics, Physics, Humanities).
- **BS Computer Science timetable:** sections A, B and C of semesters 1–8 plus 1D (24 sections; 1B, the R sections and semesters 9–10 were not imported), as 8 intakes (semester 1 = FA26 … semester 8 = SP23), 41 courses, 62 lab/theory parts, 131 offerings, 196 teacher assignments and 322 classes.

How the published grid was turned into rows: a cell in a lab room is a LAB class, others are THEORY (except a one-period lab-room class in a section that already has a full lab of that course, which is theory); a part lasts the shortest block any section uses, and longer blocks become back-to-back classes; sessions per week is the most any section has; a course offered in every section of its intake is compulsory, otherwise elective. Course codes come from the earlier data where the title matched; the other 15 codes are placeholders that can be renamed in the Courses screen.

`lab_theory.lab_theory_id` and `timetable_slots.slot_id` are `AUTO_INCREMENT`, so the portal adds rows without picking ids. Section names are unique across all intakes, compared without letter case; an elective group (`FA23-BCS-A G1`) is a section of its own. Renaming a section creates the new row, moves the offerings and classes, then removes the old row, all in one transaction.

## Connection settings

`database.DatabaseConfig` reads the login from `database.properties` in the project folder (the folder the app is started from). The file has exactly two lines, user first, password second:

```
db_user=root
db_password=your-password
```

Only the order matters: each line's value is the text after its first `=`. There are no environment variables or other locations. The database address is fixed in the code: `jdbc:mysql://localhost:3306/university_timetable?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`.

## Tables

```
programs ──< intakes ──< curriculum >── courses ──< lab_theory ──< timetable_slots >── teachers
                  └──────────────────────────────────────────────< timetable_slots
curriculum ──< course_offerings ──< teacher_assignments >── lab_theory, teachers
intakes ──< sections ──< course_offerings, timetable_slots      (by intake_id + section_name)
```

| Table | One row is | Columns |
|---|---|---|
| `programs` | A degree program | `program_id` PK, `program_name` (unique) |
| `intakes` | A batch of students (FA24 = admitted Fall 2024) | `intake_id` PK, `program_id` FK, `intake_name`, `intake_year`, `current_semester` (1–8). Unique: (`program_id`, `intake_name`) |
| `courses` | A course | `course_id` PK, `course_code` (unique), `course_title`, `credit_hours` |
| `curriculum` | "This intake studies this course in this semester" | PK (`intake_id`, `course_id`), `semester_number` (1–8), `is_compulsory` |
| `lab_theory` | The lab or the theory part of a course | `lab_theory_id` PK, `course_id` FK, `session_type` (`LAB` or `THEORY`), `duration_minutes` (multiple of 30), `sessions_per_week`. Unique: (`course_id`, `session_type`) |
| `teachers` | A teacher (`TBA` = not yet assigned) | `teacher_id` PK, `teacher_name` (unique) |
| `timetable_slots` | One real class in the university timetable | `slot_id` PK (auto-increment), `lab_theory_id` FK, `teacher_id` FK, `intake_id` FK, `section_name`, `day_of_week` (MONDAY–SATURDAY), `start_time`, `end_time`. Unique: (`section_name`, `lab_theory_id`, `day_of_week`, `start_time`) |
| `sections` | A section of an intake, or an elective group of one (portal) | `section_id` PK, `intake_id` FK, `section_name` (unique in all intakes). Unique: (`intake_id`, `section_name`), the key offerings and slots point at |
| `course_offerings` | "This curriculum course is taught to this section" (portal) | `offering_id` PK, `intake_id`, `course_id`, `section_name`. FK (`intake_id`, `course_id`) → `curriculum`; FK (`intake_id`, `section_name`) → `sections`. Unique: (`intake_id`, `course_id`, `section_name`) |
| `teacher_assignments` | The teacher of one lab/theory part of an offering (portal) | `assignment_id` PK, `offering_id`, `course_id`, `lab_theory_id`, `teacher_id`. FKs (`offering_id`, `course_id`) → `course_offerings` and (`lab_theory_id`, `course_id`) → `lab_theory`, so the part always belongs to the offered course. Unique: (`offering_id`, `lab_theory_id`) |

Notes on the design:

- **No sections table.** A section is just the text label `section_name` on a slot, e.g. `FA24-BCS-A`, or `FA23-BCS-A G1` for elective group G1. The app only needs the label to keep a course's classes together in one section.
- **No semesters table.** A semester is a number. An intake's current semester is `intakes.current_semester`; a curriculum row says which semester number a course belongs to.
- **A slot does not repeat its course.** `timetable_slots` has no `course_id`: the course is found through `lab_theory`. So a slot can never point at a lab/theory part of a different course.
- **A slot's semester is its intake's semester.** A slot belongs to an intake (`intake_id`), so its semester is that intake's `current_semester`.
- CHECK constraints keep the data sensible: durations are whole half hours, `sessions_per_week > 0`, `start_time < end_time`, days are MONDAY–SATURDAY, semesters are 1–8.

## The queries

The optimizer's SQL lives in the three DAO classes below (the portal's own queries are in the admin DAOs; see [../admin-portal.md](../admin-portal.md)) and uses `PreparedStatement` with `?` parameters. Lists of ids become `IN (?,?,?)`, built by `SqlUtil.placeholders(n)`. Five queries exist: one at startup, four each time an intake is chosen.

### 1. All intakes: `IntakeDAO.findAll`

```sql
SELECT i.intake_id, i.intake_name, i.intake_year, i.current_semester, i.program_id, p.program_name
FROM intakes i JOIN programs p ON p.program_id=i.program_id
ORDER BY i.intake_year DESC, i.intake_name
```

Fills the Session and Intake year boxes.

### 2. This semester's courses: `CourseDAO.findCourses(intake)`

```sql
SELECT c.course_id, c.course_code, c.course_title, c.credit_hours, cu.is_compulsory
FROM courses c JOIN curriculum cu ON cu.course_id=c.course_id
WHERE cu.intake_id=? AND cu.semester_number=?          -- the intake, its current semester
ORDER BY cu.is_compulsory DESC, c.course_code
```

### 3. Earlier-semester courses: `CourseDAO.findEarlierCourses(intake)`

Courses taught this term to intakes in a *lower* semester of the same program, so a student can repeat or catch up on them. Each comes with the lowest semester that has it.

```sql
SELECT c.course_id, c.course_code, c.course_title, c.credit_hours,
       MIN(i.current_semester) AS semester_number
FROM timetable_slots ts
JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id
JOIN courses c ON c.course_id=lt.course_id
JOIN intakes i ON i.intake_id=ts.intake_id
JOIN intakes own ON own.intake_id=?
WHERE i.program_id=own.program_id AND i.current_semester<own.current_semester
GROUP BY c.course_id, c.course_code, c.course_title, c.credit_hours
ORDER BY semester_number, c.course_code
```

### 4. Slots the student may join: `TimetableSlotDAO.findSlots(intake, courseIds)`

Every slot of the chosen courses taught to the student's own intake or to an intake in a lower semester. Each row is joined with its lab/theory part, course, teacher and intake:

```sql
SELECT ts.slot_id, lt.course_id, c.course_title, ts.lab_theory_id, lt.session_type,
       lt.duration_minutes, ts.teacher_id, t.teacher_name,
       i.current_semester AS semester_number, ts.section_name,
       ts.day_of_week, ts.start_time, ts.end_time
FROM timetable_slots ts
JOIN lab_theory lt ON lt.lab_theory_id=ts.lab_theory_id
JOIN courses c ON c.course_id=lt.course_id
JOIN teachers t ON t.teacher_id=ts.teacher_id
JOIN intakes i ON i.intake_id=ts.intake_id
JOIN intakes own ON own.intake_id=?
WHERE i.program_id=own.program_id AND i.current_semester<=own.current_semester
  AND lt.course_id IN (?,?,…)
  AND <validity filter>
ORDER BY lt.course_id, (ts.intake_id<>own.intake_id), ts.section_name,
         ts.lab_theory_id, ts.day_of_week, ts.start_time
```

The `ORDER BY` puts the student's **own intake's sections first**. That order matters: when two sections offer an identical combined class, `TimetableService.withoutDuplicateSections` keeps the first one, so the student's own section wins.

### 5. Lab/theory parts: `CourseDAO.findLabTheory(courseIds)`

```sql
SELECT lab_theory_id, course_id, session_type, duration_minutes, sessions_per_week
FROM lab_theory WHERE course_id IN (?,?,…) ORDER BY course_id, lab_theory_id
```

### The validity filter

Queries 4 and 5 drop slots whose length does not match their lab/theory part, or that fall outside teaching hours:

```sql
AND TIMESTAMPDIFF(MINUTE, ts.start_time, ts.end_time)=lt.duration_minutes
AND ts.start_time>=TIME('09:00:00') AND ts.end_time<=TIME('20:00:00')
```

The hours come from `model.TeachingDay.START` and `END`. The university runs 08:30–20:30; every slot was shifted 30 minutes later on import, so classes fall between 09:00 and 20:00.

## Mapping rows to Java objects

| Query | Java object (in `model`) | Collected in |
|---|---|---|
| 1 | `Intake(id, name, year, currentSemester, programName, programId)` | `datastructures.ArrayList<Intake>` |
| 2, 3 | `Course(id, code, title, creditHours, compulsory, earlierSemester)` (`earlierSemester` is 0 for query 2) | `ArrayList<Course>` |
| 4, 5 | `TimetableSlot(id, courseId, courseTitle, labTheoryId, sessionType, durationMinutes, teacherId, teacherName, semesterNumber, sectionName, dayOfWeek, startTime, endTime)` | `ArrayList<TimetableSlot>` |
| 6 | `LabTheory(id, courseId, sessionType, durationMinutes, sessionsPerWeek)` | `ArrayList<LabTheory>` |

`TIME` columns become `java.time.LocalTime` through `ResultSet.getTime(...).toLocalTime()`.

## How the data was converted from the old schema

The earlier schema had `academic_schemes`, `cohorts`, `semesters`, `sections`, `scheme_courses`, `course_session_requirements`, `time_slots` and `course_offerings`. The data was converted like this:

| Old | New |
|---|---|
| `academic_schemes` + `cohorts` (one cohort per scheme) | `intakes` (`admission_batch` → `intake_name`, `academic_year` → `intake_year`, cohort's `current_semester`) |
| `scheme_courses` (`semester_id`) | `curriculum` (`semester_number`; `course_category` dropped) |
| `course_session_requirements` | `lab_theory` (`required_sessions` → `sessions_per_week`) |
| `course_offerings` + `sections` | `timetable_slots`: `section_id` → the section's name, with `class_group` appended (`FA23-BCS-A` + `G1` → `FA23-BCS-A G1`); `section_id` → the section's cohort → `intake_id` |
| `semesters`, `sections`, `time_slots` | removed |
| Unused columns: `degree_title`, `department`, `duration_years`, `is_active`, `course_type`, `designation`, `status`, `is_locked`, `data_source`, `academic_semester`, `course_id` on offerings | removed (every row had the same value, or the value can be found through another table) |
