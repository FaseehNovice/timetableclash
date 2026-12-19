package service.admin;

import database.DatabaseConnection;

// Everything the administration screens may do, for one signed-in session.
// It can only be built from a session that AdminAuthService handed out, and
// every service refuses to run once that session has logged out.
public final class AdminPortal {
    private final AdminSession session;
    private final DashboardService dashboard;
    private final TeacherService teachers;
    private final CourseService courses;
    private final AcademicService academics;
    private final CurriculumService curriculum;
    private final OfferingService offerings;
    private final SectionService sections;
    private final PeriodFitService periodFit;
    private final ScheduleService schedule;

    public AdminPortal(DatabaseConnection database, AdminSession session) {
        session.requireActive();
        this.session = session;
        TransactionRunner runner = new TransactionRunner(database, session);
        dashboard = new DashboardService(runner);
        teachers = new TeacherService(runner);
        courses = new CourseService(runner);
        academics = new AcademicService(runner);
        curriculum = new CurriculumService(runner);
        offerings = new OfferingService(runner);
        sections = new SectionService(runner);
        periodFit = new PeriodFitService(runner);
        schedule = new ScheduleService(runner);
    }

    public AdminSession session() {
        return session;
    }

    public DashboardService dashboard() {
        return dashboard;
    }

    public TeacherService teachers() {
        return teachers;
    }

    public CourseService courses() {
        return courses;
    }

    public AcademicService academics() {
        return academics;
    }

    public CurriculumService curriculum() {
        return curriculum;
    }

    public OfferingService offerings() {
        return offerings;
    }

    public SectionService sections() {
        return sections;
    }

    public PeriodFitService periodFit() {
        return periodFit;
    }

    public ScheduleService schedule() {
        return schedule;
    }
}
