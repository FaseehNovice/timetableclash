# UML class diagram

This diagram shows the main classes, interfaces, records and dependencies in
`TimeTableClash`. It focuses on the application architecture, the domain model
and the data structures; Swing helper classes are omitted where they do not
affect the core design.

```mermaid
classDiagram
    direction LR

    class Main {
        +main(String[] args) void
    }

    class MainFrame {
        -TimetableService timetableService
        -PlacementService placementService
        -TimetableEditHistory history
        -CourseCatalog catalog
        -HashSet~Integer~ selected
        -Timetable current
        +showMaximized() void
    }

    class CourseSelectionPanel {
        +setIntakes(ArrayList~Intake~) void
        +setCatalog(CourseCatalog, HashSet~Integer~) void
        +setIntakeListener(Consumer) void
        +setSelectionListener(Consumer) void
        +setSelectedSilently(HashSet~Integer~) void
        +setTeachers(HashMap~Integer,String~) void
    }

    class TimetablePanel {
        +grid() TimetableGrid
        +courseList() CourseListPanel
        +notification() NotificationComponent
    }

    class TimetableGrid {
        +setData(CourseCatalog, ArrayList~TimetableItem~, ArrayList~TimetableItem~) void
        +setDropHandler(DropHandler) void
    }

    class CourseListPanel {
        +setData(CourseCatalog, Timetable, HashSet~Integer~, HashMap, ArrayList~TimetableSlot~) void
        +setRemoveListener(IntConsumer) void
    }

    class TimetableRepository {
        <<interface>>
        +sourceName() String
        +findIntakes() ArrayList~Intake~
        +findCourses(Intake) ArrayList~Course~
        +findEarlierCourses(Intake) ArrayList~Course~
        +findLabTheory(ArrayList~Integer~) ArrayList~LabTheory~
        +findSlots(Intake, ArrayList~Integer~) ArrayList~TimetableSlot~
    }

    class DatabaseRepository {
        -IntakeDAO intakeDAO
        -CourseDAO courseDAO
        -TimetableSlotDAO slotDAO
    }

    class IntakeDAO {
        +findAll() ArrayList~Intake~
    }
    class CourseDAO {
        +findCourses(Intake) ArrayList~Course~
        +findEarlierCourses(Intake) ArrayList~Course~
        +findLabTheory(ArrayList~Integer~) ArrayList~LabTheory~
    }
    class TimetableSlotDAO {
        +findSlots(Intake, ArrayList~Integer~) ArrayList~TimetableSlot~
    }
    class DatabaseConnection {
        +getConnection() Connection
    }
    class DatabaseConfig {
        +load() DatabaseConfig
        +url() String
        +user() String
        +password() String
    }

    class TimetableService {
        +getIntakes() ArrayList~Intake~
        +loadCatalog(Intake) CourseCatalog
        +optimize(CourseCatalog, HashSet~Integer~) OptimizationResult
    }

    class PlacementService {
        +placeCourse(Timetable, CourseCatalog, TimetableSlot) PlacementResult
        +moveItem(Timetable, CourseCatalog, TimetableItem, TimetableSlot) PlacementResult
        +availableOptions(Timetable, CourseCatalog, HashSet~Integer~) ArrayList~TimetableSlot~
    }

    class TimetableEditHistory {
        -Stack~EditSnapshot~ undoStack
        -Stack~EditSnapshot~ redoStack
        -EditSnapshot current
        +reset(EditSnapshot) void
        +push(EditSnapshot) void
        +undo() EditSnapshot
        +redo() EditSnapshot
    }

    class TimetableOptimizer {
        -ArrayList~TimetableSlot~ candidates
        +optimize(int, ArrayList~LabTheory~, int) OptimizationResult
    }
    class ConstraintValidator {
        +isCompatible(TimetableSlot, ArrayList, int)$ boolean
        +isValidSlot(TimetableSlot, int)$ boolean
    }
    class ConflictDetector {
        +overlaps(TimetableSlot, TimetableSlot)$ boolean
    }
    class ScheduleScorer {
        +score(ArrayList~TimetableItem~)$ ScheduleMetrics
    }
    class ClashAnalyzer {
        +findClashes(ArrayList~TimetableItem~)$ HashMap
        +clashesWith(TimetableItem, ArrayList~TimetableItem~)$ ArrayList
    }

    class Intake {
        <<record>>
        int id
        String name
        int year
        int currentSemester
        String programName
        +season() String
    }
    class Course {
        <<record>>
        int id
        String code
        String title
        int creditHours
        boolean compulsory
        int earlierSemester
    }
    class LabTheory {
        <<record>>
        int id
        int courseId
        String sessionType
        int durationMinutes
        int sessionsPerWeek
    }
    class TimetableSlot {
        <<record>>
        int id
        int courseId
        int labTheoryId
        int teacherId
        String teacherName
        int semesterNumber
        String sectionName
        String dayOfWeek
        LocalTime startTime
        LocalTime endTime
    }
    class TimetableItem {
        <<record>>
        TimetableSlot slot
        int occurrence
    }
    class Timetable {
        -ArrayList~TimetableItem~ items
        +items() ArrayList~TimetableItem~
    }
    class CourseCatalog {
        +intake() Intake
        +courses() ArrayList~Course~
        +labTheories() ArrayList~LabTheory~
        +slots() ArrayList~TimetableSlot~
        +slotsFor(int) ArrayList~TimetableSlot~
    }
    class EditSnapshot {
        <<record>>
        Timetable timetable
        HashSet~Integer~ selectedCourseIds
    }
    class OptimizationResult {
        <<record>>
        Timetable timetable
        ScheduleMetrics metrics
        boolean clashFree
        String problem
    }

    class ArrayList~T~ {
        +add(T) void
        +get(int) T
        +remove(int) T
        +sort(Comparator) void
    }
    class HashMap~K,V~ {
        +put(K, V) V
        +get(K) V
        +keys() ArrayList~K~
        +values() ArrayList~V~
    }
    class HashSet~T~ {
        +add(T) boolean
        +contains(T) boolean
        +remove(T) boolean
    }
    class Stack~T~ {
        +push(T) void
        +pop() T
        +peek() T
    }

    Main --> MainFrame
    Main --> DatabaseRepository
    MainFrame *-- CourseSelectionPanel
    MainFrame *-- TimetablePanel
    TimetablePanel *-- TimetableGrid
    TimetablePanel *-- CourseListPanel
    MainFrame --> TimetableService
    MainFrame --> PlacementService
    MainFrame --> TimetableEditHistory

    DatabaseRepository ..|> TimetableRepository
    DatabaseRepository --> IntakeDAO
    DatabaseRepository --> CourseDAO
    DatabaseRepository --> TimetableSlotDAO
    IntakeDAO --> DatabaseConnection
    CourseDAO --> DatabaseConnection
    TimetableSlotDAO --> DatabaseConnection
    DatabaseConnection --> DatabaseConfig

    TimetableService --> TimetableRepository
    TimetableService --> TimetableOptimizer
    TimetableService ..> CourseCatalog : creates
    TimetableOptimizer --> ConstraintValidator
    TimetableOptimizer --> ScheduleScorer
    ConstraintValidator --> ConflictDetector
    PlacementService --> ClashAnalyzer
    PlacementService --> ConflictDetector
    ClashAnalyzer --> ConflictDetector

    TimetableEditHistory *-- Stack
    TimetableEditHistory o-- EditSnapshot
    EditSnapshot --> Timetable
    EditSnapshot --> HashSet
    Timetable *-- TimetableItem
    Timetable --> ArrayList
    TimetableItem --> TimetableSlot
    CourseCatalog --> Intake
    CourseCatalog o-- Course
    CourseCatalog o-- LabTheory
    CourseCatalog o-- TimetableSlot
    CourseCatalog --> HashMap
    OptimizationResult --> Timetable
    HashSet --> HashMap
    HashMap --> ArrayList
```

## Relationship summary

| From | To | Kind | Meaning |
|---|---|---|---|
| `Main` | `MainFrame`, `DatabaseRepository` | creates | Wires the app together at startup |
| `MainFrame` | `CourseSelectionPanel`, `TimetablePanel` | composition | The window owns its two halves |
| `MainFrame` | `TimetableService`, `PlacementService`, `TimetableEditHistory` | uses | The controller is the only UI class that calls the backend |
| `DatabaseRepository` | `TimetableRepository` | implements | The service depends only on the interface |
| `DatabaseRepository` | the three DAOs | uses | Each DAO owns the SQL of one area |
| `TimetableService` | `TimetableOptimizer` | creates and uses | One optimizer per optimize call |
| `TimetableOptimizer` | `ConstraintValidator`, `ScheduleScorer` | uses | Rules and scoring |
| `TimetableEditHistory` | `Stack<EditSnapshot>` | composition | Two stacks: undo and redo |
| `Timetable` | `TimetableItem` | composition | A timetable is its list of placed classes |
| `TimetableItem` | `TimetableSlot` | association | Which real class was chosen |
| `CourseCatalog` | `Course`, `LabTheory`, `TimetableSlot` | aggregation | Everything loaded for one intake, indexed by `HashMap`s |
| `HashSet` | `HashMap` | composition | A set is the keys of a map |
| `HashMap` | `ArrayList` | composition | Buckets and the insertion order are array lists |
