# Database ER diagram (crow's foot notation)

The `university_timetable` database has 10 tables, all created by `sql/schema.sql`. The optimizer reads 7 of them; the Administration Portal also uses `sections`, `course_offerings` and `teacher_assignments`. The diagram below is written in Mermaid; GitHub and VS Code (with a Mermaid extension) draw it. To see it in a browser, open [database-er-diagram.html](database-er-diagram.html).

## How to read crow's foot notation

| Symbol | Meaning |
|---|---|
| `\|\|` | exactly one |
| `o{` | zero or many |
| PK | primary key |
| FK | foreign key |
| UK | part of a unique key |

So `programs ||--o{ intakes` reads: one program has zero or many intakes, and every intake belongs to exactly one program.

## Diagram

```mermaid
erDiagram
    programs ||--o{ intakes : "admits"
    intakes ||--o{ curriculum : "studies"
    courses ||--o{ curriculum : "appears in"
    courses ||--o{ lab_theory : "has parts"
    intakes ||--o{ sections : "is split into"
    curriculum ||--o{ course_offerings : "offered as"
    sections ||--o{ course_offerings : "takes"
    course_offerings ||--o{ teacher_assignments : "staffed by"
    lab_theory ||--o{ teacher_assignments : "for part"
    teachers ||--o{ teacher_assignments : "assigned"
    lab_theory ||--o{ timetable_slots : "taught in"
    teachers ||--o{ timetable_slots : "teaches"
    sections ||--o{ timetable_slots : "attends"

    programs {
        INT program_id PK
        VARCHAR program_name UK
    }
    intakes {
        INT intake_id PK
        INT program_id FK "UK with intake_name"
        VARCHAR intake_name UK "e.g. FA24"
        INT intake_year
        INT current_semester "1-8"
    }
    courses {
        INT course_id PK
        VARCHAR course_code UK
        VARCHAR course_title
        INT credit_hours
    }
    curriculum {
        INT intake_id PK, FK
        INT course_id PK, FK
        INT semester_number "1-8"
        BOOLEAN is_compulsory
    }
    lab_theory {
        INT lab_theory_id PK "auto increment"
        INT course_id FK "UK with session_type"
        VARCHAR session_type UK "LAB or THEORY"
        INT duration_minutes "whole 90-minute periods"
        INT sessions_per_week
    }
    teachers {
        INT teacher_id PK
        VARCHAR teacher_name UK "TBA = placeholder"
    }
    sections {
        INT section_id PK
        INT intake_id FK "UK with section_name"
        VARCHAR section_name UK "e.g. FA24-BCS-A or FA23-BCS-A G1"
    }
    course_offerings {
        INT offering_id PK
        INT intake_id FK "to curriculum and sections"
        INT course_id FK "to curriculum"
        VARCHAR section_name FK "to sections"
    }
    teacher_assignments {
        INT assignment_id PK
        INT offering_id FK "UK with lab_theory_id"
        INT course_id FK
        INT lab_theory_id FK
        INT teacher_id FK
    }
    timetable_slots {
        INT slot_id PK
        INT lab_theory_id FK
        INT teacher_id FK
        INT intake_id FK "to intakes and sections"
        VARCHAR section_name FK "to sections"
        VARCHAR day_of_week "MONDAY-SATURDAY"
        TIME start_time "a period start"
        TIME end_time "by 16:30"
    }
```

## Relationships

| Relationship | Meaning |
|---|---|
| programs 1 — many intakes | BS Computer Science admits FA26, SP26, … SP23 |
| intakes many — many courses, through curriculum | Each intake studies each course in one semester; `is_compulsory` marks core courses |
| courses 1 — many lab_theory | Usually one THEORY row, plus one LAB row for courses with a lab |
| lab_theory 1 — many timetable_slots | Every real class of that lab/theory part, across all sections |
| teachers 1 — many timetable_slots | Who teaches each class |
| intakes 1 — many timetable_slots | Which intake the class's section belongs to (and so its semester) |
| intakes 1 — many sections | FA25-BCS-A, FA25-BCS-B, …; an elective group (FA23-BCS-A G1) is a section of its own |
| curriculum 1 — many course_offerings | A curriculum course offered to one section (`(intake_id, course_id)` points at `curriculum`) |
| sections 1 — many course_offerings, timetable_slots | `(intake_id, section_name)` points at `sections`, so no offering or class names a missing section |
| course_offerings 1 — many teacher_assignments | One teacher for each lab/theory part of an offering; only that teacher may teach its classes |

None of the foreign keys cascade: the portal deletes dependent rows itself, in one transaction, after asking.

## Which tables the app uses

| Table | Read by | For |
|---|---|---|
| `programs` | `IntakeDAO.findAll` | The program name shown under the intake boxes |
| `intakes` | `IntakeDAO`, `CourseDAO`, `TimetableSlotDAO` | The intake list; the current semester; which slots belong to which semester |
| `courses` | `CourseDAO`, `TimetableSlotDAO` | Course code, title, credit hours |
| `curriculum` | `CourseDAO.findCourses` | This semester's courses and which are compulsory |
| `lab_theory` | `CourseDAO.findLabTheory`, `TimetableSlotDAO` | How many classes a week, and how long |
| `teachers` | `TimetableSlotDAO` | Teacher names |
| `timetable_slots` | `CourseDAO.findEarlierCourses`, `TimetableSlotDAO` | Every class the student could attend |

| `sections`, `course_offerings`, `teacher_assignments` | the Administration Portal's DAOs (`SectionDAO`, `OfferingDAO`, `TeacherDAO`, `DashboardDAO`) | Managing sections, which courses each section takes, and who teaches each part |

Every table is used; none is only decoration.
