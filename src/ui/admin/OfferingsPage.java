package ui.admin;

import datastructures.ArrayList;
import datastructures.HashSet;
import model.AdminSlot;
import model.CourseOffering;
import model.Intake;
import model.LabTheory;
import model.OfferingRow;
import model.Program;
import model.ProgramSummary;
import model.Teacher;
import model.TeacherAssignment;
import service.admin.AdminErrors;
import service.admin.ValidationException;
import ui.Theme;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.PlaceholderField;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.regex.Pattern;

// Which curriculum courses are actually offered to which section, and who
// teaches each lab/theory part. A curriculum course is "Not offered" until an
// offering is created for it.
public final class OfferingsPage extends AdminPage {
    private static final String[] STATUS_FILTERS = {"All statuses", "Not offered",
            "Not assigned", "Partly assigned", "Assigned", "No sessions defined"};

    private final IntakeSelector selector = new IntakeSelector(true);
    private final RowTableModel<OfferingRow> model =
            new RowTableModel<OfferingRow>("Course code", "Course title", "Semester", "Intake",
                    "Section", "Teacher", "Assignment status", "Classes") {
                @Override
                protected Object value(OfferingRow row, int column) {
                    return switch (column) {
                        case 0 -> row.entry().course().code();
                        case 1 -> row.entry().course().title()
                                + (row.entry().course().compulsory() ? "" : "  (elective)");
                        case 2 -> row.entry().semester();
                        case 3 -> selectedIntakeName();
                        case 4 -> row.offered() ? row.offering().sectionName() : "—";
                        case 5 -> row.teacherText();
                        case 6 -> status(row);
                        default -> row.offered() ? row.scheduledSessions() + " / "
                                + row.requiredSessions() : "—";
                    };
                }
            };
    private final JTable table = AdminUI.table(model);
    private final TableRowSorter<RowTableModel<OfferingRow>> sorter = new TableRowSorter<>(model);
    private final PlaceholderField search = AdminUI.search("Search code, title, teacher…");
    private final JComboBox<String> statusFilter = AdminUI.combo();
    private final JLabel detail = AdminUI.muted(" ");
    private final CustomButton offer = new CustomButton("Offer to section…");
    private final CustomButton assign = new CustomButton("Assign teachers…");
    private final CustomButton schedule = CustomButton.secondary("Schedule classes");
    private final CustomButton rename = CustomButton.secondary("Rename section");
    private final CustomButton withdraw = new CustomButton("Withdraw", UIUtils.DANGER);
    private int loadRequest;
    private Object pending;

    public OfferingsPage(AdminContext context) {
        super(context, "Offerings & Teachers", "Sections and teachers per course");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(refresh);
        for (JComponent button : new JComponent[] {offer, assign, schedule, rename, withdraw}) {
            guard(button);
        }
        for (String filter : STATUS_FILTERS) {
            statusFilter.addItem(filter);
        }
        table.setRowSorter(sorter);
        AdminUI.widths(table, 100, 250, 80, 70, 120, 250, 150, 70);
        AdminUI.emptyText(table, "No curriculum courses for this semester. Add them under "
                + "Curriculum.");
        search.setPreferredSize(new Dimension(190, 32));
        statusFilter.setPreferredSize(new Dimension(160, 32));

        JPanel filters = AdminUI.transparent(new BorderLayout(14, 0));
        filters.add(selector, BorderLayout.WEST);
        JPanel right = AdminUI.transparent(new GridLayout(2, 2, 10, 4));
        right.add(AdminUI.caption("Search"));
        right.add(AdminUI.caption("Status"));
        right.add(search);
        right.add(statusFilter);
        filters.add(right, BorderLayout.EAST);

        JPanel bottom = AdminUI.transparent(new BorderLayout(10, 0));
        bottom.add(detail, BorderLayout.CENTER);
        bottom.add(AdminUI.rightRow(offer, assign, schedule, rename, withdraw), BorderLayout.EAST);

        JPanel content = AdminUI.transparent(new BorderLayout(0, 10));
        content.add(filters, BorderLayout.NORTH);
        content.add(AdminUI.scroll(table), BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);
        setBody(AdminUI.card(content, 14));

        selector.setListener(new Runnable() {
            @Override
            public void run() {
                loadRows(null);
            }
        });
        statusFilter.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                applyFilter();
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                applyFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                applyFilter();
            }
        });
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                showDetail();
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                OfferingRow row = selected();
                if (event.getClickCount() == 2 && row != null) {
                    if (row.offered()) {
                        assignTeachers();
                    } else {
                        offerCourse();
                    }
                }
            }
        });
        refresh.addActionListener(listener(0));
        offer.addActionListener(listener(1));
        assign.addActionListener(listener(2));
        schedule.addActionListener(listener(3));
        rename.addActionListener(listener(4));
        withdraw.addActionListener(listener(5));
        updateGuarded();
    }

    private ActionListener listener(int action) {
        return new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (isRunning()) {
                    return;
                }
                switch (action) {
                    case 0 -> refresh();
                    case 1 -> offerCourse();
                    case 2 -> assignTeachers();
                    case 3 -> {
                        OfferingRow row = selected();
                        if (row != null && row.offered()) {
                            context.showPage("slots", row.offering());
                        }
                    }
                    case 4 -> renameSection();
                    default -> withdrawOffering();
                }
            }
        };
    }

    private static AdminUI.Pill status(OfferingRow row) {
        return switch (row.status()) {
            case NOT_OFFERED -> new AdminUI.Pill("Not offered", UIUtils.MUTED);
            case NO_SESSIONS -> new AdminUI.Pill("No sessions defined", UIUtils.WARNING);
            case UNASSIGNED -> new AdminUI.Pill("Not assigned", UIUtils.DANGER);
            case PARTLY_ASSIGNED -> new AdminUI.Pill("Partly assigned", UIUtils.WARNING);
            case ASSIGNED -> new AdminUI.Pill(row.scheduledSessions() >= row.requiredSessions()
                    ? "Assigned · scheduled" : "Assigned", UIUtils.SUCCESS);
        };
    }

    private String selectedIntakeName() {
        Intake intake = selector.selectedIntake();
        return intake == null ? "" : intake.name();
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        OfferingRow row = selected();
        if (component == offer) {
            return row != null;
        }
        if (component == assign || component == schedule || component == rename
                || component == withdraw) {
            return row != null && row.offered();
        }
        return true;
    }

    private OfferingRow selected() {
        return AdminUI.selected(table, model);
    }

    private void applyFilter() {
        String text = search.getText().trim();
        int status = statusFilter.getSelectedIndex();
        Pattern pattern = text.isEmpty() ? null
                : Pattern.compile(Pattern.quote(text), Pattern.CASE_INSENSITIVE);
        sorter.setRowFilter(new RowFilter<RowTableModel<OfferingRow>, Integer>() {
            @Override
            public boolean include(Entry<? extends RowTableModel<OfferingRow>,
                    ? extends Integer> entry) {
                OfferingRow row = entry.getModel().row(entry.getIdentifier());
                if (status > 0 && row.status().ordinal() != statusOrdinal(status)) {
                    return false;
                }
                if (pattern == null) {
                    return true;
                }
                for (int i = 0; i < entry.getValueCount(); i++) {
                    if (pattern.matcher(entry.getStringValue(i)).find()) {
                        return true;
                    }
                }
                return false;
            }
        });
    }

    private static int statusOrdinal(int filterIndex) {
        return switch (filterIndex) {
            case 1 -> OfferingRow.Status.NOT_OFFERED.ordinal();
            case 2 -> OfferingRow.Status.UNASSIGNED.ordinal();
            case 3 -> OfferingRow.Status.PARTLY_ASSIGNED.ordinal();
            case 4 -> OfferingRow.Status.ASSIGNED.ordinal();
            default -> OfferingRow.Status.NO_SESSIONS.ordinal();
        };
    }

    private void showDetail() {
        updateGuarded();
        OfferingRow row = selected();
        if (row == null) {
            detail.setText("Select a course. Double-click to offer it or assign teachers.");
            return;
        }
        StringBuilder text = new StringBuilder(row.entry().course().code());
        if (!row.offered()) {
            text.append(" is in the curriculum but not offered yet.");
        } else {
            text.append(" · ").append(row.offering().sectionName());
            for (LabTheory part : row.parts()) {
                TeacherAssignment a = row.assignmentFor(part.id());
                text.append("  ·  ").append(part.isLab() ? "Lab " : "Theory ")
                        .append(part.durationMinutes()).append(" min × ")
                        .append(part.sessionsPerWeek()).append(": ")
                        .append(a == null ? "no teacher" : a.teacherName());
            }
            if (row.parts().isEmpty()) {
                text.append("  ·  add lab/theory parts under Courses before assigning teachers");
            }
        }
        detail.setText(text.toString());
    }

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
                if (pending instanceof CourseOffering offering) {
                    selector.select(offering.intakeId(), offering.semester());
                    focus = offering.id();
                }
                pending = null;
                loadRows(focus);
            }
        });
    }

    private void loadRows(Integer focusOfferingId) {
        Intake intake = selector.selectedIntake();
        int semester = selector.semester();
        Integer keep = focusOfferingId;
        if (keep == null && selected() != null && selected().offered()) {
            keep = selected().offering().id();
        }
        Integer focus = keep;
        int request = ++loadRequest;
        if (intake == null || semester < 0) {
            model.setRows(new ArrayList<>());
            showDetail();
            return;
        }
        run("Loading offerings…", new Job<ArrayList<OfferingRow>>() {
            @Override
            public ArrayList<OfferingRow> call() throws Exception {
                return context.portal().offerings().rows(intake.id(), semester);
            }
        }, new Then<ArrayList<OfferingRow>>() {
            @Override
            public void accept(ArrayList<OfferingRow> rows) {
                if (request != loadRequest) {
                    return;
                }
                model.setRows(rows);
                int offered = 0;
                int notOffered = 0;
                int needTeacher = 0;
                for (OfferingRow row : rows) {
                    if (!row.offered()) {
                        notOffered++;
                    } else {
                        offered++;
                        if (row.status() != OfferingRow.Status.ASSIGNED) {
                            needTeacher++;
                        }
                    }
                }
                setSubtitle(offered + " offered  ·  " + notOffered + " not offered  ·  "
                        + needTeacher + " need a teacher");
                if (focus != null) {
                    for (int i = 0; i < table.getRowCount(); i++) {
                        OfferingRow row = model.row(table.convertRowIndexToModel(i));
                        if (row.offered() && row.offering().id() == focus) {
                            table.setRowSelectionInterval(i, i);
                            table.scrollRectToVisible(table.getCellRect(i, 0, true));
                        }
                    }
                }
                showDetail();
            }
        });
    }

    private void offerCourse() {
        OfferingRow row = selected();
        Intake intake = selector.selectedIntake();
        if (row == null || intake == null) {
            return;
        }
        run("Loading sections…", new Job<ArrayList<String>>() {
            @Override
            public ArrayList<String> call() throws Exception {
                return context.portal().offerings().sections(intake.id());
            }
        }, new Then<ArrayList<String>>() {
            @Override
            public void accept(ArrayList<String> sections) {
                openOfferForm(row, intake, sections);
            }
        });
    }

    private void openOfferForm(OfferingRow row, Intake intake, ArrayList<String> sections) {
        JComboBox<String> section = AdminUI.combo();
        section.setEditable(true);
        Theme.styleCombo(section);
        section.setEditable(true);
        for (String name : sections) {
            section.addItem(name);
        }
        if (sections.isEmpty()) {
            section.addItem(intake.name() + "-A");
        }
        java.awt.Component editor = section.getEditor().getEditorComponent();
        editor.setBackground(UIUtils.SURFACE);
        editor.setForeground(UIUtils.TEXT);
        FormDialog form = new FormDialog(context, "Offer " + row.entry().course().code(),
                "Create offering");
        form.addWide(AdminUI.muted(row.entry().course().title() + "  ·  " + intake.name()
                + ", semester " + row.entry().semester()));
        form.addField("Section", section);
        form.addWide(AdminUI.muted("Pick an existing section or type a new one, e.g. "
                + intake.name() + "-BCS-A or " + intake.name() + "-BCS-A G1 for an elective "
                + "group."));
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                Object value = section.getEditor().getItem();
                String name = value == null ? "" : value.toString();
                context.portal().offerings().offer(intake.id(), row.entry().course().id(), name);
                return row.entry().course().code() + " is now offered to " + name.trim()
                        + ". Assign its teachers next.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            loadRows(null);
        }
    }

    private void renameSection() {
        OfferingRow row = selected();
        if (row == null || !row.offered()) {
            return;
        }
        javax.swing.JTextField section = AdminUI.field(20);
        section.setText(row.offering().sectionName());
        FormDialog form = new FormDialog(context, "Rename section", "Save");
        form.addWide(AdminUI.muted(row.offering().label()));
        form.addField("Section", section);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                context.portal().offerings().renameSection(row.offering().id(), section.getText());
                return "Section renamed.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            loadRows(null);
        }
    }

    private void withdrawOffering() {
        OfferingRow row = selected();
        if (row == null || !row.offered()) {
            return;
        }
        CourseOffering offering = row.offering();
        run("Checking classes…", new Job<Integer>() {
            @Override
            public Integer call() throws Exception {
                return context.portal().offerings().scheduledClasses(offering.id());
            }
        }, new Then<Integer>() {
            @Override
            public void accept(Integer classes) {
                String message = "Withdraw " + offering.label() + "? Its teacher assignments "
                        + "are removed and the course goes back to \"Not offered\".";
                if (classes > 0) {
                    message += "\n\nIt has " + classes + " class(es) in the timetable. They "
                            + "will be DELETED too, and students will no longer see them in "
                            + "the optimizer.";
                }
                if (!AdminDialogs.confirm(context.window(), "Withdraw offering", message,
                        classes > 0 ? "Withdraw and delete " + classes + " class(es)"
                                : "Withdraw", true)) {
                    return;
                }
                run("Withdrawing offering…", new Job<Integer>() {
                    @Override
                    public Integer call() throws Exception {
                        return context.portal().offerings().withdraw(offering.id(), classes > 0);
                    }
                }, new Then<Integer>() {
                    @Override
                    public void accept(Integer removed) {
                        success(offering.label() + " withdrawn"
                                + (removed > 0 ? "; " + removed + " class(es) deleted." : "."));
                        loadRows(null);
                    }
                });
            }
        });
    }

    // ----- Teacher assignment -----

    private void assignTeachers() {
        OfferingRow row = selected();
        if (row == null || !row.offered()) {
            return;
        }
        if (row.parts().isEmpty()) {
            AdminDialogs.message(context.window(), "No session parts", row.entry().course().code()
                    + " has no lab or theory parts yet. Add them under Courses first.", true);
            return;
        }
        run("Loading teachers…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {context.portal().teachers().teachers(),
                        context.portal().schedule().slotsForOffering(row.offering().id())};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                new AssignDialog(row, (ArrayList<Teacher>) value[0],
                        (ArrayList<AdminSlot>) value[1]).open();
            }
        });
    }

    private static final Teacher NONE = new Teacher(0, "— not assigned —");

    // One teacher picker per lab/theory part, and the chosen teacher's week:
    // their saved classes (grey), free periods (teal) and this part's classes
    // (red where the teacher is already busy).
    private final class AssignDialog {
        private final OfferingRow row;
        private final ArrayList<AdminSlot> ownClasses;
        private final ArrayList<JComboBox<Teacher>> pickers = new ArrayList<>();
        private final WeeklyGrid grid = new WeeklyGrid();
        private final JLabel gridTitle = AdminUI.caption(" ");
        private final JLabel conflicts = AdminUI.muted(" ");
        private int previewRequest;

        private AssignDialog(OfferingRow row, ArrayList<Teacher> teachers,
                             ArrayList<AdminSlot> ownClasses) {
            this.row = row;
            this.ownClasses = ownClasses;
            for (LabTheory part : row.parts()) {
                JComboBox<Teacher> picker = AdminUI.combo();
                picker.addItem(NONE);
                TeacherAssignment current = row.assignmentFor(part.id());
                for (Teacher teacher : teachers) {
                    picker.addItem(teacher);
                    if (current != null && current.teacherId() == teacher.id()) {
                        picker.setSelectedItem(teacher);
                    }
                }
                picker.addActionListener(new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent event) {
                        preview(part, picker);
                    }
                });
                picker.addFocusListener(new java.awt.event.FocusAdapter() {
                    @Override
                    public void focusGained(java.awt.event.FocusEvent event) {
                        preview(part, picker);
                    }
                });
                pickers.add(picker);
            }
        }

        private void open() {
            FormDialog form = new FormDialog(context, "Assign teachers · "
                    + row.offering().label(), "Save assignments");
            for (int i = 0; i < row.parts().size(); i++) {
                LabTheory part = row.parts().get(i);
                form.addField((part.isLab() ? "Lab" : "Theory") + " teacher  ("
                        + part.durationMinutes() + " min × " + part.sessionsPerWeek() + ")",
                        pickers.get(i));
            }
            grid.setLabel(WeeklyGrid.Label.TEACHER);
            grid.setPreferredSize(new Dimension(860, 330));
            JPanel gridBox = AdminUI.transparent(new BorderLayout(0, 6));
            gridBox.add(gridTitle, BorderLayout.NORTH);
            gridBox.add(AdminUI.gridCard(grid), BorderLayout.CENTER);
            JPanel under = AdminUI.transparent(new BorderLayout());
            under.add(WeeklyGrid.legend(true, false, false), BorderLayout.WEST);
            under.add(conflicts, BorderLayout.SOUTH);
            gridBox.add(under, BorderLayout.SOUTH);
            form.addWide(gridBox);
            form.onSubmit(new FormDialog.Submit() {
                @Override
                public String run() throws Exception {
                    return save();
                }
            });
            preview(row.parts().get(0), pickers.get(0));
            if (form.open()) {
                success(form.resultMessage());
                loadRows(null);
            }
        }

        private String save() throws Exception {
            ArrayList<Integer> partIds = new ArrayList<>();
            ArrayList<Integer> teacherIds = new ArrayList<>();
            for (int i = 0; i < row.parts().size(); i++) {
                LabTheory part = row.parts().get(i);
                Teacher chosen = (Teacher) pickers.get(i).getSelectedItem();
                int newId = chosen == null ? 0 : chosen.id();
                TeacherAssignment current = row.assignmentFor(part.id());
                int oldId = current == null ? 0 : current.teacherId();
                if (newId != oldId) {
                    partIds.add(part.id());
                    teacherIds.add(newId);
                }
            }
            if (partIds.isEmpty()) {
                throw new ValidationException("Nothing changed.");
            }
            int[] parts = new int[partIds.size()];
            int[] teachers = new int[partIds.size()];
            for (int i = 0; i < parts.length; i++) {
                parts[i] = partIds.get(i);
                teachers[i] = teacherIds.get(i);
            }
            int moved = context.portal().offerings().saveAssignments(row.offering().id(), parts,
                    teachers);
            return "Teachers saved for " + row.offering().label()
                    + (moved > 0 ? "; " + moved + " scheduled class(es) moved to the new "
                    + "teacher." : ".");
        }

        // Loads the chosen teacher's saved week and marks clashes with this
        // part's scheduled classes.
        private void preview(LabTheory part, JComboBox<Teacher> picker) {
            Teacher teacher = (Teacher) picker.getSelectedItem();
            int request = ++previewRequest;
            ArrayList<AdminSlot> partClasses = new ArrayList<>();
            for (AdminSlot slot : ownClasses) {
                if (slot.slot().labTheoryId() == part.id()) {
                    partClasses.add(slot);
                }
            }
            if (teacher == null || teacher.id() == 0) {
                gridTitle.setText((part.isLab() ? "Lab" : "Theory")
                        + " · choose a teacher to see their week");
                grid.setBusy(new ArrayList<>());
                grid.setFree(new ArrayList<>());
                grid.setSlots(partClasses, null);
                conflicts.setText(" ");
                return;
            }
            gridTitle.setText(teacher.name() + "'s week · " + (part.isLab() ? "lab" : "theory")
                    + " classes of this offering in colour");
            new SwingWorker<ArrayList<AdminSlot>, Void>() {
                @Override
                protected ArrayList<AdminSlot> doInBackground() throws Exception {
                    return context.portal().schedule().slotsForTeacher(teacher.id());
                }

                @Override
                protected void done() {
                    if (request != previewRequest) {
                        return;
                    }
                    try {
                        ArrayList<AdminSlot> week = get();
                        ArrayList<AdminSlot> others = new ArrayList<>();
                        HashSet<Integer> partIds = new HashSet<>();
                        for (AdminSlot slot : partClasses) {
                            partIds.add(slot.id());
                        }
                        for (AdminSlot slot : week) {
                            if (!partIds.contains(slot.id())) {
                                others.add(slot);
                            }
                        }
                        HashSet<Integer> clash = new HashSet<>();
                        int clashCount = 0;
                        if (!teacher.isPlaceholder()) {
                            for (AdminSlot mine : partClasses) {
                                for (AdminSlot other : others) {
                                    if (scheduling.ConflictDetector.overlaps(mine.slot(),
                                            other.slot())) {
                                        clash.add(mine.id());
                                        clashCount++;
                                        break;
                                    }
                                }
                            }
                        }
                        grid.setBusy(others);
                        grid.setFree(new ArrayList<>());
                        grid.setSlots(partClasses, clash);
                        conflicts.setText(clashCount == 0
                                ? others.size() + " other class(es) this week. "
                                + (partClasses.isEmpty() ? "This part has no classes yet."
                                : "No clash with this part's " + partClasses.size()
                                + " class(es).")
                                : clashCount + " of this part's classes clash with "
                                + teacher.name() + "'s timetable (red). Saving will be refused.");
                        conflicts.setForeground(clashCount == 0 ? UIUtils.MUTED
                                : new java.awt.Color(252, 165, 165));
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    } catch (Exception ex) {
                        conflicts.setText(AdminErrors.describe(ex));
                    }
                }
            }.execute();
        }
    }
}
