package ui.admin;

import datastructures.ArrayList;
import model.ClassPeriods;
import model.CourseSummary;
import model.LabTheory;
import model.TeachingDay;
import service.admin.Inputs;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.PlaceholderField;

import javax.swing.JComboBox;
import javax.swing.JComponent;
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

// Courses and, for the selected course, its lab and theory requirements.
public final class CoursesPage extends AdminPage {
    private final RowTableModel<CourseSummary> model =
            new RowTableModel<CourseSummary>("ID", "Code", "Title", "Credit hours", "Parts",
                    "Curricula", "Classes") {
                @Override
                protected Object value(CourseSummary row, int column) {
                    return switch (column) {
                        case 0 -> row.course().id();
                        case 1 -> row.course().code();
                        case 2 -> row.course().title();
                        case 3 -> row.course().creditHours();
                        case 4 -> row.sessionParts() == 0
                                ? new AdminUI.Pill("None", UIUtils.WARNING)
                                : (Object) row.sessionParts();
                        case 5 -> row.curriculumEntries();
                        default -> row.timetableSlots();
                    };
                }
            };
    private final RowTableModel<LabTheory> partModel =
            new RowTableModel<LabTheory>("Session type", "Duration", "Sessions per week",
                    "Weekly minutes") {
                @Override
                protected Object value(LabTheory row, int column) {
                    return switch (column) {
                        case 0 -> new AdminUI.Pill(UIUtils.sessionLabel(row.sessionType()),
                                row.isLab() ? UIUtils.LAB : UIUtils.THEORY);
                        case 1 -> row.durationMinutes() + " min";
                        case 2 -> row.sessionsPerWeek();
                        default -> row.durationMinutes() * row.sessionsPerWeek();
                    };
                }
            };
    private final JTable table = AdminUI.table(model);
    private final JTable parts = AdminUI.table(partModel);
    private final PlaceholderField search = AdminUI.search("Search courses…");
    private final CustomButton add = new CustomButton("Add course");
    private final CustomButton edit = CustomButton.secondary("Edit");
    private final CustomButton delete = new CustomButton("Delete", UIUtils.DANGER);
    private final CustomButton prepare = new CustomButton("Set up for scheduling…",
            UIUtils.SUCCESS);
    private final CustomButton addPart = new CustomButton("Add part");
    private final CustomButton editPart = CustomButton.secondary("Edit part");
    private final CustomButton deletePart = new CustomButton("Delete part", UIUtils.DANGER);
    private final javax.swing.JLabel partTitle = AdminUI.heading("Session requirements");
    private int partRequest;

    public CoursesPage(AdminContext context) {
        super(context, "Courses", "Catalogue and lab/theory requirements");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(prepare);
        addAction(add);
        addAction(edit);
        addAction(delete);
        addAction(refresh);
        guard(addPart);
        guard(editPart);
        guard(deletePart);

        AdminUI.searchable(table, model, search);
        AdminUI.widths(table, 60, 110, 0, 100, 70, 80, 70);
        AdminUI.widths(parts, 140, 110, 150, 140);
        AdminUI.emptyText(parts, "No lab/theory parts. Select a course, then \"Add part\".");
        AdminUI.emptyText(table, "No courses match.");

        JPanel top = AdminUI.transparent(new BorderLayout(0, 10));
        top.add(search, BorderLayout.NORTH);
        top.add(AdminUI.scroll(table), BorderLayout.CENTER);

        JPanel partBox = AdminUI.transparent(new BorderLayout(0, 10));
        JPanel partHead = AdminUI.transparent(new BorderLayout());
        partHead.add(partTitle, BorderLayout.WEST);
        partHead.add(AdminUI.rightRow(addPart, editPart, deletePart), BorderLayout.EAST);
        partBox.add(partHead, BorderLayout.NORTH);
        partBox.add(AdminUI.scroll(parts), BorderLayout.CENTER);
        partBox.add(AdminUI.muted("Each course has at most one LAB and one THEORY part. "
                + "Durations fill whole class periods: 90 minutes (one period), 180 (two)..."),
                BorderLayout.SOUTH);
        JComponent partCard = AdminUI.card(partBox, 14);
        partCard.setPreferredSize(new Dimension(400, 230));

        JPanel body = AdminUI.transparent(new BorderLayout(0, 14));
        body.add(AdminUI.card(top, 14), BorderLayout.CENTER);
        body.add(partCard, BorderLayout.SOUTH);
        setBody(body);

        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting()) {
                    loadParts();
                }
            }
        });
        parts.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                updateGuarded();
            }
        });
        table.addMouseListener(doubleClick(1));
        parts.addMouseListener(doubleClick(5));
        add.addActionListener(listener(0));
        edit.addActionListener(listener(1));
        delete.addActionListener(listener(2));
        refresh.addActionListener(listener(3));
        addPart.addActionListener(listener(4));
        editPart.addActionListener(listener(5));
        deletePart.addActionListener(listener(6));
        prepare.addActionListener(listener(7));
        prepare.setToolTipText("Add the course to an intake's curriculum, offer it to a section "
                + "and assign its teachers, in one step");
        updateGuarded();
    }

    private MouseAdapter doubleClick(int action) {
        return new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    listener(action).actionPerformed(null);
                }
            }
        };
    }

    private ActionListener listener(int action) {
        return new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (isRunning()) {
                    return;
                }
                switch (action) {
                    case 0 -> courseForm(null);
                    case 1 -> {
                        if (selected() != null) {
                            courseForm(selected());
                        }
                    }
                    case 2 -> deleteCourse();
                    case 3 -> refresh();
                    case 4 -> partForm(null);
                    case 5 -> {
                        if (selectedPart() != null) {
                            partForm(selectedPart());
                        }
                    }
                    case 6 -> deletePart();
                    default -> prepare();
                }
            }
        };
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == edit || component == delete || component == addPart) {
            return selected() != null;
        }
        if (component == prepare) {
            return selected() != null && selected().sessionParts() > 0;
        }
        if (component == editPart || component == deletePart) {
            return selectedPart() != null;
        }
        return true;
    }

    private CourseSummary selected() {
        return AdminUI.selected(table, model);
    }

    private LabTheory selectedPart() {
        return AdminUI.selected(parts, partModel);
    }

    @Override
    public void refresh() {
        Integer keep = selected() == null ? null : selected().course().id();
        run("Loading courses…", new Job<ArrayList<CourseSummary>>() {
            @Override
            public ArrayList<CourseSummary> call() throws Exception {
                return context.portal().courses().summaries();
            }
        }, new Then<ArrayList<CourseSummary>>() {
            @Override
            public void accept(ArrayList<CourseSummary> rows) {
                model.setRows(rows);
                int withoutParts = 0;
                for (CourseSummary row : rows) {
                    if (row.sessionParts() == 0) {
                        withoutParts++;
                    }
                }
                setSubtitle(rows.size() + " course(s)  ·  " + withoutParts
                        + " without session requirements");
                if (keep != null) {
                    for (int i = 0; i < table.getRowCount(); i++) {
                        if (model.row(table.convertRowIndexToModel(i)).course().id() == keep) {
                            table.setRowSelectionInterval(i, i);
                            table.scrollRectToVisible(table.getCellRect(i, 0, true));
                        }
                    }
                }
                loadParts();
            }
        });
    }

    private void loadParts() {
        updateGuarded();
        CourseSummary row = selected();
        int request = ++partRequest;
        if (row == null) {
            partTitle.setText("Session requirements");
            partModel.setRows(new ArrayList<>());
            return;
        }
        partTitle.setText("Session requirements  ·  " + row.course().code());
        run("Loading session parts…", new Job<ArrayList<LabTheory>>() {
            @Override
            public ArrayList<LabTheory> call() throws Exception {
                return context.portal().courses().parts(row.course().id());
            }
        }, new Then<ArrayList<LabTheory>>() {
            @Override
            public void accept(ArrayList<LabTheory> rows) {
                if (request == partRequest) {
                    partModel.setRows(rows);
                    updateGuarded();
                }
            }
        });
    }

    private int nextId() {
        int max = 0;
        for (CourseSummary row : model.rows()) {
            max = Math.max(max, row.course().id());
        }
        return max + 1;
    }

    private void courseForm(CourseSummary existing) {
        boolean isNew = existing == null;
        JTextField id = AdminUI.field(8);
        JTextField code = AdminUI.field(12);
        JTextField title = AdminUI.field(30);
        JTextField credits = AdminUI.field(4);
        if (isNew) {
            id.setText(String.valueOf(nextId()));
            credits.setText("3");
        } else {
            id.setText(String.valueOf(existing.course().id()));
            id.setEnabled(false);
            code.setText(existing.course().code());
            title.setText(existing.course().title());
            credits.setText(String.valueOf(existing.course().creditHours()));
        }
        FormDialog form = new FormDialog(context, isNew ? "Add course" : "Edit course",
                isNew ? "Add course" : "Save changes");
        form.addField("Course ID", id);
        form.addField("Course code", code);
        form.addField("Course title", title);
        form.addField("Credit hours", credits);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                int courseId = Inputs.integer(id.getText(), "Course ID");
                int hours = Inputs.integer(credits.getText(), "Credit hours");
                if (isNew) {
                    context.portal().courses().create(courseId, code.getText(), title.getText(),
                            hours);
                    return "Course " + code.getText().trim().toUpperCase()
                            + " added. Next: add its lab/theory parts below, then "
                            + "\"Set up for scheduling\".";
                }
                context.portal().courses().update(courseId, code.getText(), title.getText(), hours);
                return "Course saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }

    private void deleteCourse() {
        CourseSummary row = selected();
        if (row == null) {
            return;
        }
        if (row.curriculumEntries() > 0 || row.timetableSlots() > 0) {
            AdminDialogs.message(context.window(), "Course in use", row.course().code()
                    + " is in " + row.curriculumEntries() + " curriculum entr"
                    + (row.curriculumEntries() == 1 ? "y" : "ies") + " and has "
                    + row.timetableSlots() + " timetable class(es).\n\nRemove it from those "
                    + "curricula (Curriculum screen) and its classes first.", true);
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Delete course", "Delete "
                + row.course().code() + " – " + row.course().title()
                + (row.sessionParts() > 0 ? " and its " + row.sessionParts()
                + " lab/theory part(s)" : "") + "? This cannot be undone.", "Delete", true)) {
            return;
        }
        run("Deleting course…", new Job<Integer>() {
            @Override
            public Integer call() throws Exception {
                return context.portal().courses().delete(row.course().id());
            }
        }, new Then<Integer>() {
            @Override
            public void accept(Integer removedParts) {
                success(row.course().code() + " deleted"
                        + (removedParts > 0 ? " with " + removedParts + " part(s)." : "."));
                refresh();
            }
        });
    }

    private void partForm(LabTheory existing) {
        CourseSummary course = selected();
        if (course == null) {
            return;
        }
        boolean isNew = existing == null;
        JComboBox<String> type = AdminUI.combo();
        type.addItem("THEORY");
        type.addItem("LAB");
        // Classes fill whole periods of 90 minutes: one period, two (a lab)...
        JComboBox<Integer> duration = AdminUI.combo();
        int longest = TeachingDay.minutesBetween(ClassPeriods.FIRST, ClassPeriods.DAY_END);
        for (int minutes = ClassPeriods.LENGTH_MINUTES; minutes <= longest;
             minutes += ClassPeriods.LENGTH_MINUTES) {
            duration.addItem(minutes);
        }
        if (existing != null && !ClassPeriods.isWhole(existing.durationMinutes())) {
            // Saved before the periods existed; shown as it is, saving asks for a whole period.
            duration.insertItemAt(existing.durationMinutes(), 0);
        }
        JComboBox<Integer> perWeek = AdminUI.combo();
        for (int count = 1; count <= 6; count++) {
            perWeek.addItem(count);
        }
        if (isNew) {
            boolean hasTheory = false;
            for (LabTheory part : partModel.rows()) {
                hasTheory |= !part.isLab();
            }
            type.setSelectedItem(hasTheory ? "LAB" : "THEORY");
            duration.setSelectedItem(hasTheory ? 180 : 90);
            perWeek.setSelectedItem(hasTheory ? 1 : 2);
        } else {
            type.setSelectedItem(existing.sessionType());
            duration.setSelectedItem(existing.durationMinutes());
            perWeek.setSelectedItem(existing.sessionsPerWeek());
        }
        FormDialog form = new FormDialog(context, (isNew ? "Add session part · " : "Edit "
                + "session part · ") + course.course().code(), isNew ? "Add part" : "Save changes");
        form.addField("Session type", type);
        form.addField("Duration (minutes)", duration);
        form.addField("Sessions per week", perWeek);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                String sessionType = (String) type.getSelectedItem();
                int minutes = (Integer) duration.getSelectedItem();
                int count = (Integer) perWeek.getSelectedItem();
                if (isNew) {
                    context.portal().courses().addPart(course.course().id(), sessionType,
                            minutes, count);
                    return UIUtils.sessionLabel(sessionType) + " part added to "
                            + course.course().code() + ".";
                }
                context.portal().courses().updatePart(existing.id(), sessionType, minutes, count);
                return "Session part saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage() + (isNew ? " When the parts are complete, use \"Set up "
                    + "for scheduling\"." : ""));
            refresh();
        }
    }

    // Loads what the set-up form needs, opens it, and on success goes to the
    // Timetable Slots screen with the new offering selected.
    private void prepare() {
        CourseSummary row = selected();
        if (row == null) {
            return;
        }
        run("Loading intakes and teachers…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {context.portal().courses().parts(row.course().id()),
                        context.portal().academics().intakes(),
                        context.portal().teachers().teachers()};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                ArrayList<LabTheory> courseParts = (ArrayList<LabTheory>) value[0];
                if (courseParts.isEmpty()) {
                    handle(new service.admin.ValidationException(row.course().code()
                            + " has no lab/theory parts yet. Add them below first."));
                    return;
                }
                model.CourseOffering offering = new PrepareCourseDialog(context, row.course(),
                        courseParts, (ArrayList<model.Intake>) value[1],
                        (ArrayList<model.Teacher>) value[2]).open();
                if (offering != null) {
                    success(row.course().code() + " is ready for " + offering.sectionName()
                            + ". Place its classes on the timetable.");
                    context.showPage("slots", offering);
                }
            }
        });
    }

    private void deletePart() {
        LabTheory part = selectedPart();
        CourseSummary course = selected();
        if (part == null || course == null) {
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Delete session part", "Delete the "
                + UIUtils.sessionLabel(part.sessionType()).toLowerCase() + " part of "
                + course.course().code() + "? Parts with teacher assignments or timetable "
                + "classes cannot be deleted.", "Delete", true)) {
            return;
        }
        run("Deleting session part…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().courses().deletePart(part.id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success("Session part deleted.");
                refresh();
            }
        });
    }
}
