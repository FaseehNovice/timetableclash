package ui.admin;

import datastructures.ArrayList;
import datastructures.HashSet;
import model.AdminSlot;
import model.CourseOffering;
import model.CurriculumEntry;
import model.Intake;
import model.OfferingRow;
import model.Program;
import model.ProgramSummary;
import model.Section;
import service.admin.ScheduleService;
import service.admin.ValidationException;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.NotificationComponent;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

// Sections of an intake: create, rename and delete them, and manage one
// section at a time: the courses offered to it (offer, withdraw, assign
// teachers) and its week.
public final class SectionsPage extends AdminPage {
    private final IntakeSelector selector = new IntakeSelector(false, false);
    private final RowTableModel<Section> model =
            new RowTableModel<Section>("Section", "Courses", "Classes", "Teachers") {
                @Override
                protected Object value(Section row, int column) {
                    return switch (column) {
                        case 0 -> row.name();
                        case 1 -> row.courses();
                        case 2 -> row.classes();
                        default -> row.courses() == 0
                                ? new AdminUI.Pill("No courses", UIUtils.MUTED)
                                : row.coursesWithoutTeacher() > 0
                                ? new AdminUI.Pill(row.coursesWithoutTeacher() + " missing",
                                UIUtils.DANGER)
                                : new AdminUI.Pill("Complete", UIUtils.SUCCESS);
                    };
                }
            };
    private final RowTableModel<OfferingRow> courseModel =
            new RowTableModel<OfferingRow>("Code", "Course", "Section", "Teacher", "Classes") {
                @Override
                protected Object value(OfferingRow row, int column) {
                    return switch (column) {
                        case 0 -> row.offering().courseCode();
                        case 1 -> row.offering().courseTitle()
                                + (row.entry().course().compulsory() ? "" : "  (elective)");
                        case 2 -> row.offering().sectionName();
                        case 3 -> row.status() == OfferingRow.Status.ASSIGNED
                                ? row.teacherText()
                                : new AdminUI.Pill(row.teacherText(), row.status()
                                == OfferingRow.Status.PARTLY_ASSIGNED ? UIUtils.WARNING
                                : UIUtils.DANGER);
                        default -> new AdminUI.Pill(row.scheduledSessions() + " / "
                                + row.requiredSessions(), row.requiredSessions() > 0
                                && row.scheduledSessions() >= row.requiredSessions()
                                ? UIUtils.SUCCESS : row.scheduledSessions() > 0
                                ? UIUtils.WARNING : UIUtils.MUTED);
                    };
                }
            };
    private final JTable table = AdminUI.table(model);
    private final JTable courses = AdminUI.table(courseModel);
    private final WeeklyGrid grid = new WeeklyGrid();
    private final JLabel detailName = AdminUI.heading("Select a section");
    private final JLabel detailInfo = AdminUI.muted(" ");
    private final CustomButton add = new CustomButton("Add section");
    private final CustomButton rename = CustomButton.secondary("Rename");
    private final CustomButton delete = new CustomButton("Delete", UIUtils.DANGER);
    private final CustomButton offer = CustomButton.secondary("Offer course…");
    private final CustomButton withdraw = CustomButton.secondary("Withdraw course");
    private final CustomButton assign = CustomButton.secondary("Assign teachers…");
    private final CustomButton timetable = new CustomButton("Edit timetable");
    // Every curriculum course of the intake's current semester, for "Offer course…".
    private ArrayList<CurriculumEntry> semesterCourses = new ArrayList<>();
    private Object pending;
    private int loadRequest;
    private int detailRequest;

    public SectionsPage(AdminContext context) {
        super(context, "Sections", "Sections of each intake and what they study");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(add);
        addAction(rename);
        addAction(delete);
        addAction(refresh);
        guard(offer);
        guard(withdraw);
        guard(assign);
        guard(timetable);

        AdminUI.widths(table, 150, 70, 70, 100);
        AdminUI.emptyText(table, "No sections yet. Use \"Add section\".");
        JPanel left = AdminUI.transparent(new BorderLayout(0, 10));
        left.add(selector, BorderLayout.NORTH);
        left.add(AdminUI.scroll(table), BorderLayout.CENTER);
        left.add(AdminUI.muted("Elective groups (e.g. FA23-BCS-A G1) follow their section."),
                BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(430, 10));

        AdminUI.widths(courses, 75, 210, 115, 230, 60);
        AdminUI.emptyText(courses, "No courses offered to this section. Use \"Offer course…\".");
        JPanel heading = AdminUI.transparent(new BorderLayout(10, 4));
        JPanel titles = AdminUI.transparent(new BorderLayout(0, 4));
        titles.add(detailName, BorderLayout.NORTH);
        titles.add(detailInfo, BorderLayout.CENTER);
        heading.add(titles, BorderLayout.CENTER);
        heading.add(AdminUI.row(offer, withdraw, assign, timetable), BorderLayout.SOUTH);
        JPanel courseBox = AdminUI.transparent(new BorderLayout(0, 6));
        courseBox.add(heading, BorderLayout.NORTH);
        JComponent courseScroll = AdminUI.scroll(courses);
        courseScroll.setPreferredSize(new Dimension(10, 190));
        courseBox.add(courseScroll, BorderLayout.CENTER);

        grid.setLabel(WeeklyGrid.Label.SECTION);
        grid.setEmptyMessage("Select a section to see its week.");
        JPanel week = AdminUI.transparent(new BorderLayout(0, 6));
        week.add(AdminUI.gridCard(grid), BorderLayout.CENTER);
        week.add(WeeklyGrid.legend(false, false, false), BorderLayout.SOUTH);

        JPanel detail = AdminUI.transparent(new BorderLayout(0, 12));
        detail.add(courseBox, BorderLayout.NORTH);
        detail.add(week, BorderLayout.CENTER);

        JPanel body = AdminUI.transparent(new BorderLayout(16, 0));
        body.add(left, BorderLayout.WEST);
        body.add(detail, BorderLayout.CENTER);
        left.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        setBody(body);

        selector.setListener(new Runnable() {
            @Override
            public void run() {
                loadSections(null);
            }
        });
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting()) {
                    showDetails(null);
                }
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && selected() != null) {
                    renameSection();
                }
            }
        });
        courses.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting()) {
                    updateGuarded();
                }
            }
        });
        courses.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && selectedCourse() != null) {
                    context.showPage("offerings", selectedCourse().offering());
                }
            }
        });
        grid.setClickListener(new Consumer<AdminSlot>() {
            @Override
            public void accept(AdminSlot slot) {
                context.showPage("slots", slot);
            }
        });
        add.addActionListener(listener(0));
        rename.addActionListener(listener(1));
        delete.addActionListener(listener(2));
        refresh.addActionListener(listener(3));
        offer.addActionListener(listener(4));
        withdraw.addActionListener(listener(5));
        assign.addActionListener(listener(6));
        timetable.addActionListener(listener(7));
        updateGuarded();
    }

    private ActionListener listener(int action) {
        return new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                switch (action) {
                    case 0 -> addSection();
                    case 1 -> renameSection();
                    case 2 -> deleteSection();
                    case 3 -> refresh();
                    case 4 -> offerCourse();
                    case 5 -> withdrawCourse();
                    case 6 -> {
                        if (selectedCourse() != null) {
                            context.showPage("offerings", selectedCourse().offering());
                        }
                    }
                    default -> {
                        if (selected() != null) {
                            context.showPage("slots", selected());
                        }
                    }
                }
            }
        };
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == add) {
            return selector.selectedIntake() != null;
        }
        if (component == rename || component == delete || component == offer) {
            return selected() != null;
        }
        if (component == timetable) {
            return selected() != null && courseModel.getRowCount() > 0;
        }
        if (component == withdraw || component == assign) {
            return selectedCourse() != null;
        }
        return true;
    }

    private Section selected() {
        return AdminUI.selected(table, model);
    }

    private OfferingRow selectedCourse() {
        return AdminUI.selected(courses, courseModel);
    }

    // argument: a Section to select (its intake is chosen first).
    @Override
    public void onShow(Object argument) {
        pending = argument;
        refresh();
    }

    @Override
    public void refresh() {
        run("Loading intakes…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {context.portal().academics().programs(),
                        context.portal().academics().intakes()};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                ArrayList<Program> programs = new ArrayList<>();
                for (ProgramSummary row : (ArrayList<ProgramSummary>) value[0]) {
                    programs.add(row.program());
                }
                selector.setData(programs, (ArrayList<Intake>) value[1]);
                Integer focus = null;
                if (pending instanceof Section section) {
                    selector.select(section.intakeId(), 0);
                    focus = section.id();
                }
                pending = null;
                loadSections(focus);
            }
        });
    }

    private void loadSections(Integer focusId) {
        Intake intake = selector.selectedIntake();
        Integer keep = focusId != null ? focusId : selected() == null ? null : selected().id();
        int request = ++loadRequest;
        if (intake == null) {
            model.setRows(new ArrayList<>());
            setSubtitle("Choose an intake");
            showDetails(null);
            return;
        }
        run("Loading sections…", new Job<ArrayList<Section>>() {
            @Override
            public ArrayList<Section> call() throws Exception {
                return context.portal().sections().list(intake.id());
            }
        }, new Then<ArrayList<Section>>() {
            @Override
            public void accept(ArrayList<Section> rows) {
                if (request != loadRequest) {
                    return;
                }
                model.setRows(rows);
                int empty = 0;
                int missing = 0;
                for (Section row : rows) {
                    empty += row.courses() == 0 ? 1 : 0;
                    missing += row.coursesWithoutTeacher() > 0 ? 1 : 0;
                }
                setSubtitle(intake.name() + "  ·  " + rows.size() + " section(s)"
                        + (empty > 0 ? "  ·  " + empty + " without courses" : "")
                        + (missing > 0 ? "  ·  " + missing + " missing a teacher" : ""));
                boolean found = false;
                for (int i = 0; i < rows.size(); i++) {
                    if (keep != null && rows.get(i).id() == keep) {
                        table.setRowSelectionInterval(i, i);
                        table.scrollRectToVisible(table.getCellRect(i, 0, true));
                        found = true;
                    }
                }
                if (!found && !rows.isEmpty()) {
                    table.setRowSelectionInterval(0, 0);
                }
                showDetails(null);
            }
        });
    }

    // The chosen section's courses (with its elective groups' for a
    // section) and its week. keepOffering re-selects a course row.
    private void showDetails(Integer keepOffering) {
        updateGuarded();
        Section section = selected();
        int request = ++detailRequest;
        if (section == null) {
            detailName.setText("Select a section");
            detailInfo.setText("Its courses and week appear here.");
            courseModel.setRows(new ArrayList<>());
            grid.setBaseSection(null);
            grid.setSlots(new ArrayList<>(), null);
            updateGuarded();
            return;
        }
        detailName.setText(section.name());
        detailInfo.setText(section.intakeName() + "  ·  semester " + section.currentSemester()
                + (section.isGroup() ? "  ·  elective group of " + section.baseName() : ""));
        run("Loading " + section.name() + "…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {
                        context.portal().offerings().rows(section.intakeId(),
                                section.currentSemester()),
                        context.portal().schedule().slotsForIntake(section.intakeId(), null)};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                if (request != detailRequest) {
                    return;
                }
                ArrayList<OfferingRow> all = (ArrayList<OfferingRow>) value[0];
                ArrayList<AdminSlot> slots = (ArrayList<AdminSlot>) value[1];
                ArrayList<OfferingRow> own = new ArrayList<>();
                semesterCourses = new ArrayList<>();
                HashSet<Integer> seen = new HashSet<>();
                for (OfferingRow row : all) {
                    if (seen.add(row.entry().course().id())) {
                        semesterCourses.add(row.entry());
                    }
                    if (row.offered() && belongs(section, row.offering().sectionName())) {
                        own.add(row);
                    }
                }
                ArrayList<AdminSlot> week = new ArrayList<>();
                for (AdminSlot slot : slots) {
                    if (ScheduleService.shareStudents(section.name(),
                            slot.slot().sectionName())) {
                        week.add(slot);
                    }
                }
                courseModel.setRows(own);
                for (int i = 0; i < own.size(); i++) {
                    if (keepOffering != null && own.get(i).offering().id() == keepOffering) {
                        courses.setRowSelectionInterval(i, i);
                    }
                }
                grid.setBaseSection(section.baseName());
                grid.setSlots(week, null);
                grid.setEmptyMessage("No classes in the timetable yet.");
                int scheduled = 0;
                int required = 0;
                for (OfferingRow row : own) {
                    scheduled += row.scheduledSessions();
                    required += row.requiredSessions();
                }
                detailInfo.setText(section.intakeName() + "  ·  semester "
                        + section.currentSemester()
                        + (section.isGroup() ? "  ·  elective group of " + section.baseName()
                        : "") + "  ·  " + own.size() + " course(s)  ·  " + scheduled + " of "
                        + required + " weekly classes scheduled");
                updateGuarded();
            }
        });
    }

    // A section's own offerings and, for a section, its elective groups'.
    private static boolean belongs(Section section, String offeringSection) {
        if (offeringSection.equalsIgnoreCase(section.name())) {
            return true;
        }
        return !section.isGroup() && Section.baseOf(offeringSection)
                .equalsIgnoreCase(section.name());
    }

    private void addSection() {
        Intake intake = selector.selectedIntake();
        if (intake == null) {
            return;
        }
        run("Preparing…", new Job<String>() {
            @Override
            public String call() throws Exception {
                return context.portal().sections().suggestName(intake.id());
            }
        }, new Then<String>() {
            @Override
            public void accept(String suggestion) {
                JTextField name = AdminUI.field(24);
                name.setText(suggestion);
                FormDialog form = new FormDialog(context, "Add section to " + intake.name(),
                        "Add section");
                form.addWide(AdminDialogs.text("A new section of " + intake.name() + " ("
                        + intake.programName() + "). Offer courses to it afterwards. For an "
                        + "elective group, add a space and the group to an existing section, "
                        + "e.g. " + intake.name() + "-BCS-A G1."));
                form.addField("Section name", name);
                int[] created = {0};
                form.onSubmit(new FormDialog.Submit() {
                    @Override
                    public String run() throws Exception {
                        created[0] = context.portal().sections().create(intake.id(),
                                name.getText());
                        return "Section " + name.getText().trim() + " added.";
                    }
                });
                if (form.open()) {
                    success(form.resultMessage());
                    loadSections(created[0]);
                }
            }
        });
    }

    private void renameSection() {
        Section section = selected();
        if (section == null) {
            return;
        }
        int groups = 0;
        for (Section row : model.rows()) {
            groups += !section.isGroup() && row.isGroup()
                    && row.baseName().equalsIgnoreCase(section.name()) ? 1 : 0;
        }
        JTextField name = AdminUI.field(24);
        name.setText(section.name());
        FormDialog form = new FormDialog(context, "Rename " + section.name(), "Rename");
        form.addWide(AdminDialogs.text("The new name is used on all " + section.courses()
                + " offered course(s) and " + section.classes() + " timetable class(es)"
                + (groups > 0 ? ", and its " + groups + " elective group(s) are renamed with "
                + "it (" + section.name() + " G1 becomes <new name> G1)" : "") + "."));
        form.addField("Section name", name);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                int renamed = context.portal().sections().rename(section.id(), name.getText());
                return renamed == 0 ? "The name did not change."
                        : section.name() + " renamed to " + name.getText().trim()
                        + (renamed > 1 ? " (with " + (renamed - 1) + " elective group(s))" : "")
                        + ".";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            loadSections(null);
        }
    }

    private void deleteSection() {
        Section section = selected();
        if (section == null) {
            return;
        }
        int groups = 0;
        int offered = section.courses();
        int classes = section.classes();
        for (Section row : model.rows()) {
            if (!section.isGroup() && row.isGroup()
                    && row.baseName().equalsIgnoreCase(section.name())) {
                groups++;
                offered += row.courses();
                classes += row.classes();
            }
        }
        String what = section.name() + (groups > 0 ? " and its " + groups
                + " elective group(s)" : "");
        String message = offered == 0 && classes == 0
                ? "Delete " + what + "? Nothing is offered to it."
                : "Delete " + what + "?\n\nThis also withdraws " + offered + " offered course(s) "
                + "with their teacher assignments and deletes " + classes + " timetable "
                + "class(es). The courses stay in the curriculum. This cannot be undone.";
        if (!AdminDialogs.confirm(context.window(), "Delete section", message, "Delete",
                true)) {
            return;
        }
        run("Deleting " + section.name() + "…", new Job<Integer>() {
            @Override
            public Integer call() throws Exception {
                return context.portal().sections().delete(section.id(), true);
            }
        }, new Then<Integer>() {
            @Override
            public void accept(Integer removed) {
                success(what + " deleted" + (removed > 0 ? " with " + removed
                        + " class(es)." : "."));
                loadSections(null);
            }
        });
    }

    private void offerCourse() {
        Section section = selected();
        if (section == null) {
            return;
        }
        JComboBox<CourseChoice> course = AdminUI.combo();
        for (CurriculumEntry entry : semesterCourses) {
            boolean offered = false;
            for (OfferingRow row : courseModel.rows()) {
                offered |= row.offering().courseId() == entry.course().id()
                        && row.offering().sectionName().equalsIgnoreCase(section.name());
            }
            if (!offered) {
                course.addItem(new CourseChoice(entry));
            }
        }
        if (course.getItemCount() == 0) {
            context.notify("Every course of " + section.intakeName() + "'s semester "
                    + section.currentSemester() + " is already offered to " + section.name()
                    + ". Add courses to the curriculum first.",
                    NotificationComponent.Kind.INFO);
            return;
        }
        FormDialog form = new FormDialog(context, "Offer a course to " + section.name(),
                "Offer course");
        form.addWide(AdminDialogs.text("Courses of " + section.intakeName() + "'s semester "
                + section.currentSemester() + " not yet offered to " + section.name()
                + ". Assign its teachers next, then schedule its classes."));
        form.addField("Course", course);
        int[] created = {0};
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                CourseChoice choice = (CourseChoice) course.getSelectedItem();
                if (choice == null) {
                    throw new ValidationException("Choose a course.");
                }
                created[0] = context.portal().offerings().offer(section.intakeId(),
                        choice.entry().course().id(), section.name());
                return choice.entry().course().code() + " offered to " + section.name()
                        + ". Use \"Assign teachers…\" next.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            int offeringId = created[0];
            loadSections(section.id());
            showDetails(offeringId);
        }
    }

    private void withdrawCourse() {
        OfferingRow row = selectedCourse();
        if (row == null) {
            return;
        }
        CourseOffering offering = row.offering();
        String message = "Withdraw " + offering.courseCode() + " from "
                + offering.sectionName() + "?"
                + (row.scheduledSessions() > 0 ? "\n\nIts " + row.scheduledSessions()
                + " timetable class(es) are deleted too." : "")
                + " The course stays in the curriculum.";
        if (!AdminDialogs.confirm(context.window(), "Withdraw course", message, "Withdraw",
                true)) {
            return;
        }
        run("Withdrawing…", new Job<Integer>() {
            @Override
            public Integer call() throws Exception {
                return context.portal().offerings().withdraw(offering.id(), true);
            }
        }, new Then<Integer>() {
            @Override
            public void accept(Integer removed) {
                success(offering.courseCode() + " withdrawn from " + offering.sectionName()
                        + (removed > 0 ? " with " + removed + " class(es)." : "."));
                loadSections(null);
            }
        });
    }

    private record CourseChoice(CurriculumEntry entry) {
        @Override
        public String toString() {
            return entry.course().code() + "  " + entry.course().title()
                    + (entry.course().compulsory() ? "" : "  (elective)");
        }
    }
}
