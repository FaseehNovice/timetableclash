package ui.admin;

import datastructures.ArrayList;
import datastructures.HashSet;
import model.AdminSlot;
import model.FreePeriod;
import model.Teacher;
import model.TeachingDay;
import scheduling.ConflictDetector;
import service.admin.TeacherService;
import ui.UIUtils;
import ui.components.CustomButton;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// A teacher's whole week from the saved timetable: their classes (theory and
// lab in different colours, clashes in red) and the free periods between.
public final class TeacherTimetablePage extends AdminPage {
    private final JComboBox<Teacher> teacher = AdminUI.combo();
    private final JLabel summary = AdminUI.muted(" ");
    private final WeeklyGrid grid = new WeeklyGrid();
    private final RowTableModel<AdminSlot> classModel =
            new RowTableModel<AdminSlot>("Day", "Time", "Code", "Course", "Intake", "Section",
                    "Type") {
                @Override
                protected Object value(AdminSlot row, int column) {
                    return switch (column) {
                        case 0 -> UIUtils.titleCase(row.slot().dayOfWeek());
                        case 1 -> UIUtils.timeRange(row.slot().startTime(), row.slot().endTime());
                        case 2 -> row.courseCode();
                        case 3 -> row.slot().courseTitle();
                        case 4 -> row.intakeName();
                        case 5 -> row.slot().sectionName();
                        default -> new AdminUI.Pill(UIUtils.sessionLabel(row.slot().sessionType()),
                                row.slot().isLab() ? UIUtils.LAB : UIUtils.THEORY);
                    };
                }
            };
    private final RowTableModel<FreePeriod> freeModel =
            new RowTableModel<FreePeriod>("Day", "Available", "Length") {
                @Override
                protected Object value(FreePeriod row, int column) {
                    return switch (column) {
                        case 0 -> UIUtils.titleCase(row.dayOfWeek());
                        case 1 -> UIUtils.timeRange(row.start(), row.end());
                        default -> hours(row.minutes());
                    };
                }
            };
    private boolean updatingTeachers;
    private Integer pendingTeacher;
    private int loadRequest;

    public TeacherTimetablePage(AdminContext context) {
        super(context, "Teacher Timetable", "Click a class to move or delete it");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(refresh);
        teacher.setPreferredSize(new Dimension(320, 32));
        grid.setLabel(WeeklyGrid.Label.TEACHER);
        grid.setEmptyMessage("No classes in this teacher's week: every period is available.");

        JPanel picker = AdminUI.transparent(new BorderLayout(0, 4));
        picker.add(AdminUI.caption("Teacher"), BorderLayout.NORTH);
        picker.add(teacher, BorderLayout.CENTER);
        JPanel head = AdminUI.transparent(new BorderLayout(18, 0));
        head.add(picker, BorderLayout.WEST);
        JPanel info = AdminUI.transparent(new BorderLayout(0, 4));
        info.add(AdminUI.caption(" "), BorderLayout.NORTH);
        info.add(summary, BorderLayout.CENTER);
        head.add(info, BorderLayout.CENTER);
        head.add(WeeklyGrid.legend(false, false, false), BorderLayout.SOUTH);

        JPanel top = AdminUI.transparent(new BorderLayout(0, 10));
        top.add(head, BorderLayout.NORTH);
        top.add(AdminUI.gridCard(grid), BorderLayout.CENTER);

        grid.setClickListener(new java.util.function.Consumer<AdminSlot>() {
            @Override
            public void accept(AdminSlot slot) {
                context.showPage("slots", slot);
            }
        });
        JTable classes = AdminUI.table(classModel);
        classes.setToolTipText("Double-click a class to edit it under Timetable Slots");
        classes.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent event) {
                AdminSlot slot = AdminUI.selected(classes, classModel);
                if (event.getClickCount() == 2 && slot != null) {
                    context.showPage("slots", slot);
                }
            }
        });
        AdminUI.widths(classes, 95, 105, 80, 0, 60, 135, 100);
        AdminUI.emptyText(classes, "This teacher has no classes.");
        JTable free = AdminUI.table(freeModel);
        AdminUI.widths(free, 100, 120, 110);
        AdminUI.emptyText(free, "No free periods: the whole week is taken.");
        JPanel lists = AdminUI.transparent(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.weightx = 0.68;
        c.insets = new Insets(0, 0, 0, 14);
        lists.add(AdminUI.section("Classes", null, AdminUI.scroll(classes)), c);
        c.weightx = 0.32;
        c.insets = new Insets(0, 0, 0, 0);
        lists.add(AdminUI.section("Available periods", null, AdminUI.scroll(free)), c);
        lists.setPreferredSize(new Dimension(400, 220));

        JPanel body = AdminUI.transparent(new BorderLayout(0, 14));
        body.add(AdminUI.card(top, 14), BorderLayout.CENTER);
        body.add(lists, BorderLayout.SOUTH);
        setBody(body);

        teacher.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updatingTeachers) {
                    loadWeek();
                }
            }
        });
        refresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                refresh();
            }
        });
    }

    private static String hours(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        return (h > 0 ? h + " h" : "") + (h > 0 && m > 0 ? " " : "") + (m > 0 ? m + " min" : "");
    }

    @Override
    public void onShow(Object argument) {
        if (argument instanceof Integer teacherId) {
            pendingTeacher = teacherId;
        }
        refresh();
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        return true;
    }

    @Override
    public void refresh() {
        run("Loading teachers…", new Job<ArrayList<Teacher>>() {
            @Override
            public ArrayList<Teacher> call() throws Exception {
                return context.portal().teachers().teachers();
            }
        }, new Then<ArrayList<Teacher>>() {
            @Override
            public void accept(ArrayList<Teacher> teachers) {
                Teacher current = (Teacher) teacher.getSelectedItem();
                int want = pendingTeacher != null ? pendingTeacher
                        : current == null ? -1 : current.id();
                pendingTeacher = null;
                updatingTeachers = true;
                teacher.removeAllItems();
                for (Teacher t : teachers) {
                    teacher.addItem(t);
                    if (t.id() == want) {
                        teacher.setSelectedItem(t);
                    }
                }
                updatingTeachers = false;
                loadWeek();
            }
        });
    }

    private void loadWeek() {
        Teacher chosen = (Teacher) teacher.getSelectedItem();
        int request = ++loadRequest;
        if (chosen == null) {
            grid.setSlots(new ArrayList<>(), null);
            grid.setFree(new ArrayList<>());
            classModel.setRows(new ArrayList<>());
            freeModel.setRows(new ArrayList<>());
            summary.setText("Add teachers under Teachers first.");
            return;
        }
        run("Loading " + chosen.name() + "'s week…", new Job<ArrayList<AdminSlot>>() {
            @Override
            public ArrayList<AdminSlot> call() throws Exception {
                return context.portal().teachers().timetable(chosen.id());
            }
        }, new Then<ArrayList<AdminSlot>>() {
            @Override
            public void accept(ArrayList<AdminSlot> week) {
                if (request != loadRequest) {
                    return;
                }
                ArrayList<FreePeriod> free = TeacherService.freePeriods(week);
                HashSet<Integer> clash = new HashSet<>();
                int combined = 0;
                if (!chosen.isPlaceholder()) {
                    for (int i = 0; i < week.size(); i++) {
                        for (int j = i + 1; j < week.size(); j++) {
                            AdminSlot a = week.get(i);
                            AdminSlot b = week.get(j);
                            if (!ConflictDetector.overlaps(a.slot(), b.slot())) {
                                continue;
                            }
                            boolean joint = a.slot().labTheoryId() == b.slot().labTheoryId()
                                    && a.slot().startTime().equals(b.slot().startTime())
                                    && a.slot().endTime().equals(b.slot().endTime());
                            if (joint) {
                                combined++;
                            } else {
                                clash.add(a.id());
                                clash.add(b.id());
                            }
                        }
                    }
                }
                grid.setSlots(week, clash);
                grid.setFree(new ArrayList<>()); // free time = the empty grid; listed on the right
                classModel.setRows(week);
                freeModel.setRows(free);
                int minutes = 0;
                int labs = 0;
                HashSet<String> days = new HashSet<>();
                for (AdminSlot slot : week) {
                    minutes += TeachingDay.minutesBetween(slot.slot().startTime(),
                            slot.slot().endTime());
                    if (slot.slot().isLab()) {
                        labs++;
                    }
                    days.add(slot.slot().dayOfWeek());
                }
                int freeMinutes = 0;
                for (FreePeriod period : free) {
                    freeMinutes += period.minutes();
                }
                summary.setText(week.size() + " class(es)  ·  " + (week.size() - labs)
                        + " theory, " + labs + " lab  ·  " + hours(minutes)
                        + " teaching over " + days.size() + " day(s)  ·  "
                        + hours(freeMinutes) + " available"
                        + (combined > 0 ? "  ·  " + combined + " combined class pair(s)" : "")
                        + (clash.isEmpty() ? "" : "  ·  " + clash.size() + " clashing class(es)")
                        + (chosen.isPlaceholder() ? "  ·  TBA is a placeholder, not a person"
                        : ""));
                summary.setForeground(clash.isEmpty() ? UIUtils.MUTED
                        : new java.awt.Color(252, 165, 165));
            }
        });
    }
}
