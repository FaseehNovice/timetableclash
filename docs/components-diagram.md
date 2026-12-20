# Components diagram

This component-style diagram shows the deployable process, package boundaries,
interfaces and external MySQL database. The application has no separate backend
server: all components run in the same Java process.

```mermaid
flowchart LR
    subgraph APP["Java desktop application - one process"]
        subgraph START["Startup"]
            MAIN["main.Main"]
        end

        subgraph UI["UI component"]
            FRAME["MainFrame\nUI controller"]
            SELECTION["CourseSelectionPanel"]
            TIMETABLE["TimetablePanel"]
            GRID["TimetableGrid"]
            LIST["CourseListPanel"]
            SWING["Reusable Swing components\ncards, buttons, notifications"]
        end

        subgraph SERVICES["Application services"]
            TS["TimetableService\nload catalog + optimize"]
            PS["PlacementService\nplace + move classes"]
            HISTORY["TimetableEditHistory\nundo + redo"]
        end

        subgraph SCHED["Scheduling engine"]
            OPT["TimetableOptimizer\nbacktracking search"]
            VALID["ConstraintValidator"]
            CONFLICT["ConflictDetector"]
            SCORE["ScheduleScorer"]
            CLASH["ClashAnalyzer"]
        end

        subgraph DATA["Data access"]
            REPO_IF["«interface»\nTimetableRepository"]
            DB_REPO["DatabaseRepository"]
            DAOS["IntakeDAO\nCourseDAO\nTimetableSlotDAO"]
            CONFIG["DatabaseConfig"]
            CONN["DatabaseConnection"]
        end

        subgraph MODEL["Shared domain model"]
            DOMAIN["CourseCatalog, Intake,\nCourse, LabTheory, TimetableSlot,\nTimetable, TimetableItem, ..."]
        end

        subgraph DS["Data structures"]
            DSTRUCT["ArrayList, HashMap,\nHashSet, Stack"]
        end
    end

    JDBC["JDBC driver\nmysql-connector-j"]
    MYSQL[("MySQL database\nuniversity_timetable")]

    MAIN --> FRAME
    MAIN --> DB_REPO
    MAIN --> CONFIG
    MAIN --> CONN
    DB_REPO -. "repository" .-> FRAME

    FRAME --> SELECTION
    FRAME --> TIMETABLE
    FRAME --> TS
    FRAME --> PS
    FRAME --> HISTORY
    SELECTION -. "intake / selection events" .-> FRAME
    TIMETABLE --> GRID
    TIMETABLE --> LIST
    GRID -. "drop event" .-> FRAME
    LIST -. "remove / drag event" .-> FRAME
    TIMETABLE --> SWING
    SELECTION --> SWING

    TS --> REPO_IF
    TS --> OPT
    TS --> SCORE
    PS --> CONFLICT
    PS --> CLASH
    PS --> SCORE
    OPT --> VALID
    OPT --> SCORE

    DB_REPO -. "implements" .-> REPO_IF
    DB_REPO --> DAOS
    DAOS --> CONN
    CONFIG --> CONN
    CONN --> JDBC
    JDBC --> MYSQL

    UI --> DOMAIN
    SERVICES --> DOMAIN
    SCHED --> DOMAIN
    DATA --> DOMAIN
    DOMAIN --> DSTRUCT
    SERVICES --> DSTRUCT
    SCHED --> DSTRUCT
    UI --> DSTRUCT
    DATA --> DSTRUCT

    classDef process fill:#172033,color:#ffffff,stroke:#4f46e5,stroke-width:2px;
    classDef ui fill:#1d2a44,color:#ffffff,stroke:#38bdf8,stroke-width:1px;
    classDef service fill:#1d2a44,color:#ffffff,stroke:#22c55e,stroke-width:1px;
    classDef scheduling fill:#1d2a44,color:#ffffff,stroke:#a855f7,stroke-width:1px;
    classDef data fill:#1d2a44,color:#ffffff,stroke:#f59e0b,stroke-width:1px;
    classDef model fill:#1d2a44,color:#ffffff,stroke:#94a3b8,stroke-width:1px;
    classDef external fill:#111827,color:#ffffff,stroke:#ef4444,stroke-width:2px;

    class MAIN,FRAME,SELECTION,TIMETABLE,GRID,LIST,SWING ui;
    class TS,PS,HISTORY service;
    class OPT,VALID,CONFLICT,SCORE,CLASH scheduling;
    class REPO_IF,DB_REPO,DAOS,CONFIG,CONN data;
    class DOMAIN,DSTRUCT model;
    class JDBC,MYSQL external;
```

## Component responsibilities

| Component | Responsibility |
|---|---|
| `main.Main` | Loads configuration, creates the JDBC-backed repository and starts the Swing application. |
| `UI` | Displays intakes, courses, the timetable grid and selected-course list. It reports events to `MainFrame`. |
| `MainFrame` | Controller and state owner. It connects UI events to services and refreshes every view after a change. |
| `Application services` | Loads catalogs, optimizes timetables, applies placement edits and manages undo/redo. |
| `Scheduling engine` | Checks constraints and conflicts, scores schedules, finds clashes and searches for the best timetable. |
| `Data access` | Implements `TimetableRepository`, delegates to DAOs and uses JDBC to read MySQL. |
| `Shared domain model` | Immutable records and mutable `Timetable` objects shared by UI, services, scheduling and data access. |
| `Fasha` (`ui.AdvisorChatPanel` + `ai` package) | Optional chatbot drawer. `MainFrame` hands it the catalog, timetable, selection and clashes; it sends a text snapshot to the Google Gemini API and shows advice. Changes nothing. |
| `MySQL` | External read-only source of intakes, courses, the curriculum, lab/theory parts and timetable slots. |

## Interfaces and communication

- `TimetableRepository` is the boundary between the service layer and database
  access. `TimetableService` depends on the interface, not a concrete DAO.
- `MainFrame` is the only UI component that calls application services.
- UI views communicate upward through callbacks and event handlers.
- `DatabaseConnection` and the JDBC driver are the only components that talk
  to MySQL.
- The shared domain model is passed by reference through the process; no
  network serialization or separate server API is involved. The one network
  call is the advisor's HTTPS request to Google Gemini (`ai.AdvisorClient`),
  which sends a plain-text snapshot and receives advice text.
