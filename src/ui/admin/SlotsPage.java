package ui.admin;

import datastructures.ArrayList;
import datastructures.HashSet;
import model.AdminSlot;
import model.ClassPeriods;
import model.Section;
import model.CourseOffering;
import model.Intake;
import model.LabTheory;
import model.OfferingRow;
import model.Program;
import model.ProgramSummary;
import model.SlotRequest;
import model.TeacherAssignment;
import model.TeachingDay;
import service.admin.AdminErrors;
import service.admin.ScheduleService;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.NotificationComponent;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.function.Consumer;

// The timetable manager. Pick an intake and a section: the section's week
// fills the screen, its courses are listed on the left. Select a course to
// bring its classes forward, then
//   - drag a class to another day or time (checked while dragging, saved
//     on drop),
//   - click a free period to add a class there,
//   - click a class to fine-tune or delete it in the editor below the list.
// Every save goes through ScheduleService, which checks all the rules again
// inside its transaction.
public final class SlotsPage extends AdminPage {
    private static final Color ERROR_TEXT = new Color(252, 165, 165);
    private static final Color OK_TEXT = new Color(134, 239, 172);

    private final IntakeSelector selector = new IntakeSelector(false, false);
    private static final int HINT_HEIGHT = 118;
    private static final int FORM_HEIGHT = 312;
    private final JComboBox<String> section = AdminUI.combo();
    private JComponent editorCard;
    // The section's courses: one row per offering, parts as "scheduled/required".
    private final RowTableModel<OfferingRow> courseModel =
            new RowTableModel<OfferingRow>("Course", "Theory", "Lab", "Teacher") {
                @Override
                protected Object value(OfferingRow row, int column) {
                    return switch (column) {
                        case 0 -> courseLabel(row);
                        case 1 -> partCount(row, false);
                        case 2 -> partCount(row, true);
                        default -> teachers(row);
                    };
                }
            };
    private final JTable courseList = AdminUI.table(courseModel);
    private final JLabel notOffered = AdminUI.muted(" ");
    private final CustomButton setUp = CustomButton.secondary("Set up a course…");

    // Editor (below the course list)
    private final CardLayout editorCards = new CardLayout();
    private final JPanel editor = AdminUI.transparent(editorCards);
    private final JTextArea hint = AdminDialogs.text(" ");
    private final JLabel editorTitle = AdminUI.heading(" ");
    private final JLabel editorInfo = AdminUI.muted(" ");
    private final JComboBox<PartChoice> part = AdminUI.combo();
    private final JComboBox<String> day = AdminUI.combo();
    private final JComboBox<LocalTime> start = AdminUI.combo();
    private final JLabel endLabel = AdminUI.muted(" ");
    private final JCheckBox combined = AdminUI.checkBox("Combined class with another section");
    private final JTextArea problems = AdminDialogs.text(" ");
    private final CustomButton save = new CustomButton("Save");
    private final CustomButton cancel = CustomButton.secondary("Cancel");
    private final CustomButton delete = new CustomButton("Delete", UIUtils.DANGER);

    // Week (or list) of the section
    private final WeeklyGrid grid = new WeeklyGrid();
    private final JLabel gridTitle = AdminUI.heading(" ");
    private final JLabel gridSubtitle = AdminUI.muted(" ");
    private final CustomButton weekView = new CustomButton("Week");
    private final CustomButton listView = CustomButton.secondary("List");
    private final CardLayout views = new CardLayout();
    private final JPanel viewCards = AdminUI.transparent(views);
    private final RowTableModel<AdminSlot> classModel =
            new RowTableModel<AdminSlot>("Day", "Time", "Code", "Part", "Section", "Teacher") {
                @Override
                protected Object value(AdminSlot row, int column) {
                    return switch (column) {
                        case 0 -> UIUtils.titleCase(row.slot().dayOfWeek());
                        case 1 -> UIUtils.timeRange(row.slot().startTime(), row.slot().endTime());
                        case 2 -> row.courseCode();
                        case 3 -> new AdminUI.Pill(UIUtils.sessionLabel(row.slot().sessionType()),
                                row.slot().isLab() ? UIUtils.LAB : UIUtils.THEORY);
                        case 4 -> row.slot().sectionName();
                        default -> row.slot().teacherName();
                    };
                }
            };
    private final JTable classTable = AdminUI.table(classModel);
    private final Timer checkTimer;
    private final Timer dragTimer;

    private ArrayList<OfferingRow> rows = new ArrayList<>();
    private ArrayList<AdminSlot> intakeClasses = new ArrayList<>();
    private ArrayList<AdminSlot> sectionClasses = new ArrayList<>();
    private ArrayList<AdminSlot> teacherBusy = new ArrayList<>();
    private OfferingRow selectedRow;
    private AdminSlot editingSlot;
    private boolean editorOpen;
    private boolean updating;
    private int loadRequest;
    private int busyRequest;
    private int checkRequest;
    private Object pending;
    private AdminSlot pendingEdit;
    private CourseOffering pendingOffering;
    // A section to open, from the Sections page.
    private String pendingSection;
    private SlotRequest pendingDrag;

    private record PartChoice(LabTheory part) {
        @Override
        public String toString() {
            return (part.isLab() ? "Lab" : "Theory") + "  ·  " + part.durationMinutes() + " min";
        }
    }

    public SlotsPage(AdminContext context) {
        super(context, "Timetable Slots", "Drag a class to move it");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(refresh);
        guard(save);
        guard(delete);

        for (int i = 0; i < TeachingDay.dayCount(); i++) {
            day.addItem(TeachingDay.day(i));
        }
        // Classes start only at the class periods: 09:00, 10:30, 12:00, 13:30, 15:00.
        for (int i = 0; i < ClassPeriods.COUNT; i++) {
            start.addItem(ClassPeriods.start(i));
        }
        day.setRenderer(renderer(new java.util.function.Function<Object, String>() {
            @Override
            public String apply(Object value) {
                return UIUtils.titleCase((String) value);
            }
        }));
        start.setRenderer(renderer(new java.util.function.Function<Object, String>() {
            @Override
            public String apply(Object value) {
                return UIUtils.formatTime((LocalTime) value);
            }
        }));
        combined.setToolTipText("Let the teacher teach this same part to another section at "
                + "exactly the same time (one joint class)");
        section.setPreferredSize(new Dimension(185, 32));

        setBody(buildBody());

        checkTimer = new Timer(200, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runCheck();
            }
        });
        checkTimer.setRepeats(false);
        dragTimer = new Timer(120, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runDragCheck();
            }
        });
        dragTimer.setRepeats(false);
        wire(refresh);
        showHint();
        updateGuarded();
    }

    // ------------------------------------------------------------------ layout

    private JComponent buildBody() {
        // Top: program, intake, section.
        // Same grid as the program and intake pickers, so all three line up.
        JPanel sectionBox = AdminUI.transparent(new java.awt.GridLayout(2, 1, 0, 4));
        sectionBox.add(AdminUI.caption("Section"));
        sectionBox.add(section);
        JPanel top = AdminUI.transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        top.add(selector);
        top.add(javax.swing.Box.createHorizontalStrut(10));
        top.add(sectionBox);

        // Left: the section's courses, then the editor.
        AdminUI.widths(courseList, 95, 55, 45, 0);
        AdminUI.emptyText(courseList, "No courses offered to this section.");
        JPanel coursesBox = AdminUI.transparent(new BorderLayout(0, 8));
        coursesBox.add(AdminUI.caption("Courses of this section"), BorderLayout.NORTH);
        coursesBox.add(AdminUI.scroll(courseList), BorderLayout.CENTER);
        JPanel coursesFoot = AdminUI.transparent(new BorderLayout(8, 0));
        coursesFoot.add(notOffered, BorderLayout.CENTER);
        coursesFoot.add(setUp, BorderLayout.EAST);
        coursesBox.add(coursesFoot, BorderLayout.SOUTH);

        hint.setForeground(UIUtils.MUTED);
        editor.add(hint, "hint");
        editor.add(buildForm(), "form");
        editorCard = AdminUI.card(editor, 14);
        editorCard.setPreferredSize(new Dimension(330, HINT_HEIGHT));

        JPanel left = AdminUI.transparent(new BorderLayout(0, 12));
        left.add(AdminUI.card(coursesBox, 12), BorderLayout.CENTER);
        left.add(editorCard, BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(330, 400));

        // Right: the week.
        grid.setLabel(WeeklyGrid.Label.SECTION);
        grid.setBusyShading(true);
        grid.setEmptyMessage("Choose an intake and a section to see its week.");
        AdminUI.widths(classTable, 100, 110, 100, 80, 150, 0);
        AdminUI.emptyText(classTable, "This section has no classes yet.");
        viewCards.add(AdminUI.gridCard(grid), "week");
        viewCards.add(AdminUI.scroll(classTable), "list");
        JPanel titles = AdminUI.transparent(new BorderLayout(0, 2));
        titles.add(gridTitle, BorderLayout.NORTH);
        titles.add(gridSubtitle, BorderLayout.CENTER);
        JPanel gridHead = AdminUI.transparent(new BorderLayout(12, 0));
        gridHead.add(titles, BorderLayout.CENTER);
        gridHead.add(AdminUI.rightRow(weekView, listView), BorderLayout.EAST);
        JPanel right = AdminUI.transparent(new BorderLayout(0, 10));
        right.add(gridHead, BorderLayout.NORTH);
        right.add(viewCards, BorderLayout.CENTER);
        right.add(WeeklyGrid.focusLegend(), BorderLayout.SOUTH);

        JPanel body = AdminUI.transparent(new BorderLayout(14, 12));
        body.add(top, BorderLayout.NORTH);
        body.add(left, BorderLayout.WEST);
        body.add(AdminUI.card(right, 14), BorderLayout.CENTER);
        return body;
    }

    private JComponent buildForm() {
        JPanel form = AdminUI.transparent(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        form.add(editorTitle, c);
        c.gridy++;
        c.insets = new Insets(2, 0, 10, 0);
        form.add(editorInfo, c);

        c.gridy++;
        c.insets = new Insets(0, 0, 8, 0);
        part.setPreferredSize(new Dimension(200, 30));
        form.add(labelled("Part", part), c);

        c.gridy++;
        c.gridwidth = 1;
        c.insets = new Insets(0, 0, 8, 8);
        day.setPreferredSize(new Dimension(120, 30));
        form.add(labelled("Day", day), c);
        c.gridx = 1;
        c.insets = new Insets(0, 0, 8, 0);
        start.setPreferredSize(new Dimension(90, 30));
        JPanel time = AdminUI.transparent(new BorderLayout(8, 0));
        time.add(start, BorderLayout.CENTER);
        time.add(endLabel, BorderLayout.EAST);
        form.add(labelled("Start", time), c);

        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        c.insets = new Insets(0, 0, 6, 0);
        form.add(combined, c);

        problems.setRows(3);
        JPanel box = AdminUI.transparent(new BorderLayout(0, 6));
        box.add(form, BorderLayout.NORTH);
        box.add(problems, BorderLayout.CENTER);
        box.add(AdminUI.row(save, cancel, delete), BorderLayout.SOUTH);
        return box;
    }

    private static JComponent labelled(String caption, JComponent field) {
        JPanel panel = AdminUI.transparent(new BorderLayout(0, 3));
        panel.add(AdminUI.caption(caption), BorderLayout.NORTH);
        panel.add(field, BorderLayout.CENTER);
        return panel;
    }

    private static javax.swing.ListCellRenderer<Object> renderer(
            java.util.function.Function<Object, String> text) {
        return new javax.swing.plaf.basic.BasicComboBoxRenderer() {
            @Override
            public Component getListCellRendererComponent(JList list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(value == null ? "" : text.apply(value));
                setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                setBackground(selected ? UIUtils.PRIMARY : UIUtils.SURFACE);
                setForeground(UIUtils.TEXT);
                return this;
            }
        };
    }

    // ------------------------------------------------------------------ events

    private void wire(CustomButton refresh) {
        selector.setListener(new Runnable() {
            @Override
            public void run() {
                loadIntake();
            }
        });
        section.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updating) {
                    selectedRow = null;
                    closeEditor();
                    sectionChanged();
                }
            }
        });
        courseList.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting() && !updating) {
                    selectedRow = AdminUI.selected(courseList, courseModel);
                    closeEditor();
                    courseChanged();
                }
            }
        });
        setUp.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                context.showPage("courses", null);
            }
        });
        ActionListener switchView = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                boolean week = event.getSource() == weekView;
                views.show(viewCards, week ? "week" : "list");
                weekView.setBackground(week ? UIUtils.PRIMARY : UIUtils.SURFACE_LIGHT);
                listView.setBackground(week ? UIUtils.SURFACE_LIGHT : UIUtils.PRIMARY);
            }
        };
        weekView.addActionListener(switchView);
        listView.addActionListener(switchView);

        grid.setClickListener(new Consumer<AdminSlot>() {
            @Override
            public void accept(AdminSlot slot) {
                editSlot(slot, null, null);
            }
        });
        grid.setCellHandler(new WeeklyGrid.CellHandler() {
            @Override
            public void clicked(String dayName, LocalTime time) {
                newClass(dayName, time);
            }
        });
        grid.setDragHandler(new WeeklyGrid.DragHandler() {
            @Override
            public void dragging(AdminSlot slot, String dayName, LocalTime from, LocalTime to) {
                SlotRequest request = moveRequest(slot, dayName, from, to, false);
                pendingDrag = request;
                if (request != null) {
                    dragTimer.restart();
                }
            }

            @Override
            public void dropped(AdminSlot slot, String dayName, LocalTime from, LocalTime to) {
                dragTimer.stop();
                pendingDrag = null;
                moveByDrag(slot, dayName, from, to);
            }
        });
        classTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting() && !updating) {
                    AdminSlot slot = AdminUI.selected(classTable, classModel);
                    if (slot != null) {
                        editSlot(slot, null, null);
                    }
                }
            }
        });

        ActionListener recheck = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updating && editorOpen) {
                    updateEnd();
                    checkTimer.restart();
                }
            }
        };
        part.addActionListener(recheck);
        day.addActionListener(recheck);
        start.addActionListener(recheck);
        combined.addActionListener(recheck);
        save.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                saveEditor();
            }
        });
        cancel.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                closeEditor();
                updateView();
            }
        });
        delete.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                deleteClass();
            }
        });
        refresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                refresh();
            }
        });
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "cancel");
        getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (editorOpen) {
                    closeEditor();
                    updateView();
                }
            }
        });
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == delete) {
            return editorOpen && editingSlot != null;
        }
        if (component == save) {
            return editorOpen && selectedRow != null && part.getSelectedItem() != null;
        }
        return true;
    }

    // ------------------------------------------------------------------ loading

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
                if (pending instanceof AdminSlot slot) {
                    selector.select(slot.intakeId(), 0);
                    pendingEdit = slot;
                } else if (pending instanceof CourseOffering target) {
                    selector.select(target.intakeId(), 0);
                    pendingOffering = target;
                } else if (pending instanceof Section target) {
                    selector.select(target.intakeId(), 0);
                    pendingSection = target.baseName();
                }
                pending = null;
                loadIntake();
            }
        });
    }

    // The intake's offered courses (current semester) and all its classes.
    private void loadIntake() {
        Intake intake = selector.selectedIntake();
        int request = ++loadRequest;
        if (intake == null) {
            rows = new ArrayList<>();
            intakeClasses = new ArrayList<>();
            fillSections();
            return;
        }
        int semester = intake.currentSemester();
        run("Loading timetable…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {context.portal().offerings().rows(intake.id(), semester),
                        context.portal().schedule().slotsForIntake(intake.id(), null)};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                if (request != loadRequest) {
                    return;
                }
                rows = (ArrayList<OfferingRow>) value[0];
                intakeClasses = (ArrayList<AdminSlot>) value[1];
                int waiting = 0;
                for (OfferingRow row : rows) {
                    if (!row.offered()) {
                        waiting++;
                    }
                }
                notOffered.setText(waiting == 0 ? "All offered" : waiting + " not offered");
                notOffered.setToolTipText(waiting == 0 ? "Every curriculum course of semester "
                        + semester + " is offered" : waiting + " curriculum course(s) of semester "
                        + semester + " are not offered to any section yet");
                setSubtitle(intake.name() + "  ·  semester " + semester);
                fillSections();
            }
        });
    }

    private static String base(String sectionName) {
        int space = sectionName.indexOf(' ');
        return space < 0 ? sectionName : sectionName.substring(0, space);
    }

    private void fillSections() {
        String keep = (String) section.getSelectedItem();
        String want = pendingEdit != null ? base(pendingEdit.slot().sectionName())
                : pendingOffering != null ? base(pendingOffering.sectionName())
                : pendingSection != null ? pendingSection : keep;
        pendingSection = null;
        ArrayList<String> names = new ArrayList<>();
        for (OfferingRow row : rows) {
            if (row.offered()) {
                String name = base(row.offering().sectionName());
                boolean seen = false;
                for (String n : names) {
                    seen |= n.equalsIgnoreCase(name);
                }
                if (!seen) {
                    names.add(name);
                }
            }
        }
        names.sort(new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return a.compareToIgnoreCase(b);
            }
        });
        updating = true;
        section.removeAllItems();
        for (String name : names) {
            section.addItem(name);
            if (name.equalsIgnoreCase(want)) {
                section.setSelectedItem(name);
            }
        }
        updating = false;
        sectionChanged();
    }

    // Fills the course list and the week for the chosen section.
    private void sectionChanged() {
        String chosen = (String) section.getSelectedItem();
        Integer keepOffering = pendingEdit != null ? null : pendingOffering != null
                ? Integer.valueOf(pendingOffering.id()) : selectedRow == null ? null
                : Integer.valueOf(selectedRow.offering().id());
        pendingOffering = null;
        ArrayList<OfferingRow> list = new ArrayList<>();
        sectionClasses = new ArrayList<>();
        if (chosen != null) {
            for (OfferingRow row : rows) {
                if (row.offered() && base(row.offering().sectionName()).equalsIgnoreCase(chosen)) {
                    list.add(row);
                }
            }
            for (AdminSlot slot : intakeClasses) {
                if (ScheduleService.shareStudents(chosen, slot.slot().sectionName())) {
                    sectionClasses.add(slot);
                }
            }
        }
        list.sort(new Comparator<OfferingRow>() {
            @Override
            public int compare(OfferingRow a, OfferingRow b) {
                int bySection = a.offering().sectionName().compareToIgnoreCase(
                        b.offering().sectionName());
                return bySection != 0 ? bySection
                        : a.offering().courseCode().compareTo(b.offering().courseCode());
            }
        });
        updating = true;
        courseModel.setRows(list);
        selectedRow = null;
        for (int index = 0; index < list.size(); index++) {
            OfferingRow row = list.get(index);
            boolean wanted = keepOffering != null && row.offering().id() == keepOffering;
            if (pendingEdit != null) {
                wanted = row.offering().courseId() == pendingEdit.slot().courseId()
                        && row.offering().sectionName().equalsIgnoreCase(
                        pendingEdit.slot().sectionName());
            }
            if (wanted) {
                courseList.setRowSelectionInterval(index, index);
                selectedRow = row;
            }
        }
        updating = false;
        if (selectedRow != null) {
            courseList.scrollRectToVisible(courseList.getCellRect(
                    courseList.getSelectedRow(), 0, true));
        }
        if (chosen == null) {
            gridTitle.setText(" ");
            grid.setBaseSection(null);
        } else {
            gridTitle.setText(chosen + "  ·  week");
            grid.setBaseSection(chosen);
        }
        AdminSlot edit = pendingEdit;
        pendingEdit = null;
        courseChanged();
        if (edit != null) {
            for (AdminSlot slot : sectionClasses) {
                if (slot.id() == edit.id()) {
                    editSlot(slot, null, null);
                }
            }
        }
    }

    // A course was (de)selected: its teachers' other classes become the
    // hatched "busy" band.
    private void courseChanged() {
        teacherBusy = new ArrayList<>();
        updateView();
        OfferingRow row = selectedRow;
        int request = ++busyRequest;
        if (row == null) {
            return;
        }
        ArrayList<Integer> teacherIds = new ArrayList<>();
        for (TeacherAssignment a : row.assignments()) {
            if (!a.isPlaceholder() && !teacherIds.contains(a.teacherId())) {
                teacherIds.add(a.teacherId());
            }
        }
        new SwingWorker<ArrayList<AdminSlot>, Void>() {
            @Override
            protected ArrayList<AdminSlot> doInBackground() throws Exception {
                ArrayList<AdminSlot> all = new ArrayList<>();
                for (int id : teacherIds) {
                    all.addAll(context.portal().schedule().slotsForTeacher(id));
                }
                return all;
            }

            @Override
            protected void done() {
                if (request != busyRequest) {
                    return;
                }
                try {
                    HashSet<Integer> own = new HashSet<>();
                    for (AdminSlot slot : sectionClasses) {
                        own.add(slot.id());
                    }
                    ArrayList<AdminSlot> busy = new ArrayList<>();
                    for (AdminSlot slot : get()) {
                        if (!own.contains(slot.id())) {
                            busy.add(slot);
                        }
                    }
                    teacherBusy = busy;
                    updateView();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    handle(ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    private void updateView() {
        HashSet<Integer> focus = new HashSet<>();
        if (selectedRow != null) {
            focus.add(-1); // keeps the others dimmed while the course has no classes
            for (AdminSlot slot : sectionClasses) {
                if (belongsTo(slot, selectedRow)) {
                    focus.add(slot.id());
                }
            }
        }
        grid.setSlots(sectionClasses, null);
        grid.setFocus(selectedRow == null ? null : focus);
        grid.setBusy(teacherBusy);
        grid.setHighlighted(editingSlot == null ? 0 : editingSlot.id());
        if (!editorOpen && !grid.isDragging()) {
            grid.clearProposal();
        }
        gridSubtitle.setText(section.getSelectedItem() == null ? " "
                : selectedRow == null ? "Select a course on the left to work on its classes"
                : selectedRow.offering().courseCode() + " in colour  ·  other courses dimmed  ·  "
                + "drag to move  ·  click a free period to add");
        updating = true;
        classModel.setRows(sectionClasses);
        classTable.clearSelection();
        updating = false;
        courseList.repaint();
        if (!editorOpen) {
            showHint();
        }
        updateGuarded();
    }

    private static boolean belongsTo(AdminSlot slot, OfferingRow row) {
        return slot.slot().courseId() == row.offering().courseId()
                && slot.slot().sectionName().equalsIgnoreCase(row.offering().sectionName());
    }

    private int scheduled(OfferingRow row, LabTheory p) {
        int count = 0;
        for (AdminSlot slot : intakeClasses) {
            if (slot.slot().labTheoryId() == p.id()
                    && slot.slot().sectionName().equalsIgnoreCase(row.offering().sectionName())) {
                count++;
            }
        }
        return count;
    }

    private OfferingRow rowOf(AdminSlot slot) {
        for (OfferingRow row : rows) {
            if (row.offered() && belongsTo(slot, row)) {
                return row;
            }
        }
        return null;
    }

    private void selectRow(OfferingRow row) {
        if (row == selectedRow) {
            return;
        }
        updating = true;
        for (int i = 0; i < courseModel.getRowCount(); i++) {
            if (courseModel.row(i) == row) {
                courseList.setRowSelectionInterval(i, i);
                courseList.scrollRectToVisible(courseList.getCellRect(i, 0, true));
            }
        }
        updating = false;
        selectedRow = row;
        courseChanged();
    }

    // ------------------------------------------------------------------ editor

    private void showHint() {
        editorOpen = false;
        StringBuilder text = new StringBuilder();
        if (section.getSelectedItem() == null) {
            text.append(selector.selectedIntake() == null ? "Choose an intake."
                    : "No courses are offered to this intake yet. Use \"Set up a course…\" to "
                    + "offer one.");
        } else if (selectedRow == null) {
            text.append("Select a course on the left.\n\nThen drag any of its classes to another "
                    + "day or time, or click a free period on the week to add a class.");
        } else if (selectedRow.parts().isEmpty()) {
            text.append(selectedRow.offering().courseCode()).append(" has no lab/theory parts. "
                    + "Add them under Courses.");
        } else {
            text.append(selectedRow.offering().courseCode()).append(":\n• drag a class to move "
                    + "it\n• click a free period to add a class\n• click a class to edit or "
                    + "delete it");
        }
        hint.setText(text.toString());
        editorCards.show(editor, "hint");
        resizeEditor(HINT_HEIGHT);
    }

    private void resizeEditor(int height) {
        if (editorCard != null && editorCard.getPreferredSize().height != height) {
            editorCard.setPreferredSize(new Dimension(330, height));
            editorCard.revalidate();
        }
    }

    private void closeEditor() {
        editorOpen = false;
        editingSlot = null;
        checkRequest++;
        grid.clearProposal();
        showHint();
        updateGuarded();
    }

    private void openEditor(OfferingRow row, AdminSlot slot, LabTheory chosenPart,
                            String dayName, LocalTime from) {
        editingSlot = slot;
        editorOpen = true;
        updating = true;
        part.removeAllItems();
        for (LabTheory p : row.parts()) {
            part.addItem(new PartChoice(p));
            if (p.id() == chosenPart.id()) {
                part.setSelectedIndex(part.getItemCount() - 1);
            }
        }
        part.setEnabled(slot == null && row.parts().size() > 1);
        day.setSelectedItem(dayName.toUpperCase());
        // A class saved before the periods existed opens at the period it
        // falls in, so saving it moves it onto the periods.
        start.setSelectedItem(ClassPeriods.isStart(from) ? from
                : ClassPeriods.start(ClassPeriods.periodAt(from)));
        combined.setSelected(false);
        updating = false;
        editorTitle.setText((slot == null ? "New class · " : "Move class · ")
                + row.offering().courseCode());
        updateEnd();
        problems.setText(" ");
        editorCards.show(editor, "form");
        resizeEditor(FORM_HEIGHT);
        updateView();
        checkTimer.restart();
    }

    private void editSlot(AdminSlot slot, String dayName, LocalTime from) {
        OfferingRow row = rowOf(slot);
        if (row == null) {
            context.notify(slot.courseCode() + " (" + slot.slot().sectionName() + ") is not "
                    + "an offering of this semester, so it cannot be edited here.",
                    NotificationComponent.Kind.INFO);
            return;
        }
        selectRow(row);
        LabTheory p = null;
        for (LabTheory candidate : row.parts()) {
            if (candidate.id() == slot.slot().labTheoryId()) {
                p = candidate;
            }
        }
        if (p == null) {
            return;
        }
        openEditor(row, slot, p, dayName == null ? slot.slot().dayOfWeek() : dayName,
                from == null ? slot.slot().startTime() : from);
    }

    private void newClass(String dayName, LocalTime time) {
        if (selectedRow == null) {
            context.notify("Select a course on the left first, then click a free period to add "
                    + "its class.", NotificationComponent.Kind.INFO);
            return;
        }
        LabTheory chosen = null;
        for (LabTheory p : selectedRow.parts()) {
            if (chosen == null && scheduled(selectedRow, p) < p.sessionsPerWeek()) {
                chosen = p;
            }
        }
        if (chosen == null) {
            context.notify(selectedRow.parts().isEmpty()
                    ? selectedRow.offering().courseCode() + " has no lab/theory parts yet."
                    : "Every class of " + selectedRow.offering().courseCode() + " is already "
                    + "scheduled. Drag one to move it.", NotificationComponent.Kind.INFO);
            return;
        }
        openEditor(selectedRow, null, chosen, dayName, time);
    }

    private LabTheory chosenPart() {
        PartChoice choice = (PartChoice) part.getSelectedItem();
        return choice == null ? null : choice.part();
    }

    private void updateEnd() {
        LabTheory p = chosenPart();
        LocalTime from = (LocalTime) start.getSelectedItem();
        if (p == null || from == null || selectedRow == null) {
            endLabel.setText(" ");
            editorInfo.setText(" ");
            return;
        }
        endLabel.setText("to " + UIUtils.formatTime(from.plusMinutes(p.durationMinutes())));
        TeacherAssignment a = selectedRow.assignmentFor(p.id());
        editorInfo.setText(a == null ? "No teacher assigned to this part yet"
                : (p.isLab() ? "Lab" : "Theory") + " with " + a.teacherName() + "  ·  "
                + scheduled(selectedRow, p) + "/" + p.sessionsPerWeek() + " scheduled");
        editorInfo.setForeground(a == null ? ERROR_TEXT : UIUtils.MUTED);
    }

    private SlotRequest editorRequest() {
        LabTheory p = chosenPart();
        LocalTime from = (LocalTime) start.getSelectedItem();
        if (selectedRow == null || p == null || from == null) {
            return null;
        }
        TeacherAssignment a = selectedRow.assignmentFor(p.id());
        return new SlotRequest(editingSlot == null ? 0 : editingSlot.id(),
                selectedRow.offering().id(), p.id(), a == null ? 0 : a.teacherId(),
                (String) day.getSelectedItem(), from, from.plusMinutes(p.durationMinutes()),
                combined.isSelected());
    }

    private SlotRequest moveRequest(AdminSlot slot, String dayName, LocalTime from,
                                    LocalTime to, boolean joint) {
        OfferingRow row = rowOf(slot);
        if (row == null) {
            return null;
        }
        TeacherAssignment a = row.assignmentFor(slot.slot().labTheoryId());
        return new SlotRequest(slot.id(), row.offering().id(), slot.slot().labTheoryId(),
                a == null ? slot.slot().teacherId() : a.teacherId(), dayName, from, to, joint);
    }

    private static SlotRequest withCombined(SlotRequest r) {
        return new SlotRequest(r.slotId(), r.offeringId(), r.labTheoryId(), r.teacherId(),
                r.dayOfWeek(), r.startTime(), r.endTime(), true);
    }

    // Live check of the editor (read-only, same rules as the save).
    private void runCheck() {
        SlotRequest request = editorRequest();
        if (!editorOpen || request == null) {
            return;
        }
        int id = ++checkRequest;
        grid.setProposalChecking(request.dayOfWeek(), request.startTime(), request.endTime());
        new SwingWorker<ArrayList<String>, Void>() {
            @Override
            protected ArrayList<String> doInBackground() throws Exception {
                return context.portal().schedule().check(request);
            }

            @Override
            protected void done() {
                if (id != checkRequest || !editorOpen) {
                    return;
                }
                try {
                    ArrayList<String> found = get();
                    showProblems(found);
                    grid.setProposal(request.dayOfWeek(), request.startTime(), request.endTime(),
                            found.isEmpty(), editingSlot == null ? null : found.isEmpty()
                                    ? "Move here" : "Clash");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (AdminErrors.isSessionEnded(cause)) {
                        context.sessionEnded();
                        return;
                    }
                    ArrayList<String> error = new ArrayList<>();
                    error.add(AdminErrors.describe(cause));
                    showProblems(error);
                }
            }
        }.execute();
    }

    // Live check while a class is dragged: colours the ghost green or red.
    private void runDragCheck() {
        SlotRequest request = pendingDrag;
        if (request == null) {
            return;
        }
        int id = ++checkRequest;
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                if (context.portal().schedule().check(request).isEmpty()) {
                    return Boolean.TRUE;
                }
                return context.portal().schedule().check(withCombined(request)).isEmpty()
                        ? null : Boolean.FALSE;
            }

            @Override
            protected void done() {
                if (id != checkRequest || pendingDrag != request || !grid.isDragging()) {
                    return;
                }
                try {
                    Boolean ok = get();
                    grid.setProposal(request.dayOfWeek(), request.startTime(), request.endTime(),
                            ok == null || ok, ok == null ? "Combined class" : ok ? "Move here"
                                    : "Clash");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    grid.setProposal(request.dayOfWeek(), request.startTime(), request.endTime(),
                            false, "Cannot check");
                }
            }
        }.execute();
    }

    private void showProblems(ArrayList<String> found) {
        if (found.isEmpty()) {
            problems.setForeground(OK_TEXT);
            problems.setText("✓ Fits: no clashes.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (String problem : found) {
            text.append("• ").append(problem).append('\n');
        }
        problems.setForeground(ERROR_TEXT);
        problems.setText(text.toString().trim());
    }

    // ------------------------------------------------------------------ saving

    private record DropOutcome(int savedId, ArrayList<String> problems, boolean combinedOk) {
    }

    // A dropped class: saved when it fits; when only a combined class would
    // fit, the administrator is asked; otherwise the problems are shown.
    private void moveByDrag(AdminSlot slot, String dayName, LocalTime from, LocalTime to) {
        SlotRequest request = moveRequest(slot, dayName, from, to, false);
        if (request == null) {
            grid.clearProposal();
            context.notify(slot.courseCode() + " is not an offering of this semester.",
                    NotificationComponent.Kind.INFO);
            return;
        }
        checkRequest++;
        grid.setProposalChecking(dayName, from, to);
        run("Moving class…", new Job<DropOutcome>() {
            @Override
            public DropOutcome call() throws Exception {
                ArrayList<String> found = context.portal().schedule().check(request);
                if (found.isEmpty()) {
                    return new DropOutcome(context.portal().schedule().save(request), found,
                            false);
                }
                boolean jointOk = context.portal().schedule().check(withCombined(request))
                        .isEmpty();
                return new DropOutcome(0, found, jointOk);
            }
        }, new Then<DropOutcome>() {
            @Override
            public void accept(DropOutcome outcome) {
                String where = UIUtils.titleCase(dayName) + " " + UIUtils.timeRange(from, to);
                String what = slot.courseCode() + " "
                        + UIUtils.sessionLabel(slot.slot().sessionType()).toLowerCase();
                if (outcome.savedId() > 0) {
                    success(what + " moved to " + where + ".");
                    closeEditor();
                    loadIntake();
                    return;
                }
                if (outcome.combinedOk() && AdminDialogs.confirm(context.window(),
                        "Combined class", slot.slot().teacherName() + " already teaches this "
                                + "part to another section at " + where + ". Teach both "
                                + "sections together as one combined class?",
                        "Make combined", false)) {
                    saveRequest(withCombined(request), what + " moved to " + where
                            + " as a combined class.");
                    return;
                }
                grid.clearProposal();
                context.notify(what + " cannot move to " + where + ": "
                        + outcome.problems().get(0), NotificationComponent.Kind.ERROR);
                editSlot(slot, dayName, from);
            }
        });
    }

    private void saveEditor() {
        SlotRequest request = editorRequest();
        if (request == null || isRunning()) {
            return;
        }
        LabTheory p = chosenPart();
        saveRequest(request, selectedRow.offering().courseCode() + " "
                + (p.isLab() ? "lab" : "theory") + (editingSlot == null ? " added on "
                : " moved to ") + UIUtils.titleCase(request.dayOfWeek()) + " "
                + UIUtils.timeRange(request.startTime(), request.endTime()) + ".");
    }

    private void saveRequest(SlotRequest request, String message) {
        run("Saving class…", new Job<Integer>() {
            @Override
            public Integer call() throws Exception {
                return context.portal().schedule().save(request);
            }
        }, new Then<Integer>() {
            @Override
            public void accept(Integer slotId) {
                success(message);
                closeEditor();
                loadIntake();
            }
        });
    }

    private void deleteClass() {
        AdminSlot slot = editingSlot;
        if (slot == null || isRunning()) {
            return;
        }
        String label = slot.courseCode() + " "
                + UIUtils.sessionLabel(slot.slot().sessionType()).toLowerCase() + " on "
                + UIUtils.titleCase(slot.slot().dayOfWeek()) + " "
                + UIUtils.timeRange(slot.slot().startTime(), slot.slot().endTime());
        if (!AdminDialogs.confirm(context.window(), "Delete class", "Remove " + label
                + " from the timetable? Students will no longer see it in the optimizer.",
                "Delete class", true)) {
            return;
        }
        run("Deleting class…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().schedule().delete(slot.id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success(label + " removed from the timetable.");
                closeEditor();
                loadIntake();
            }
        });
    }

    // ------------------------------------------------------------------ course table

    private static String courseLabel(OfferingRow row) {
        String section = row.offering().sectionName();
        int space = section.indexOf(' ');
        return row.offering().courseCode() + (space < 0 ? "" : "  " + section.substring(space + 1));
    }

    // "2/2" in green when complete, amber when partly scheduled, muted when
    // nothing is scheduled; blank when the course has no such part.
    private Object partCount(OfferingRow row, boolean lab) {
        for (LabTheory p : row.parts()) {
            if (p.isLab() == lab) {
                int done = scheduled(row, p);
                Color color = done >= p.sessionsPerWeek() ? UIUtils.SUCCESS
                        : done > 0 ? UIUtils.WARNING : UIUtils.MUTED;
                return new AdminUI.Pill(done + "/" + p.sessionsPerWeek(), color);
            }
        }
        return "";
    }

    private static Object teachers(OfferingRow row) {
        StringBuilder text = new StringBuilder();
        boolean missing = row.parts().isEmpty();
        for (LabTheory p : row.parts()) {
            TeacherAssignment a = row.assignmentFor(p.id());
            String name = a == null ? "no teacher" : a.teacherName();
            missing |= a == null;
            if (text.indexOf(name) < 0) {
                text.append(text.length() == 0 ? "" : ", ").append(name);
            }
        }
        if (row.parts().isEmpty()) {
            text.append("no lab/theory parts");
        }
        return missing ? new AdminUI.Pill(text.toString(), UIUtils.DANGER) : text.toString();
    }
}
