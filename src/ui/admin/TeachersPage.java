package ui.admin;

import datastructures.ArrayList;
import model.Teacher;
import model.TeacherCourse;
import model.TeacherSummary;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.PlaceholderField;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public final class TeachersPage extends AdminPage {
    private final RowTableModel<TeacherSummary> model =
            new RowTableModel<TeacherSummary>("Teacher", "Course parts", "Weekly classes") {
                @Override
                protected Object value(TeacherSummary row, int column) {
                    return switch (column) {
                        case 0 -> row.teacher().name();
                        case 1 -> row.assignedCourses();
                        default -> row.weeklyClasses();
                    };
                }
            };
    private final RowTableModel<TeacherCourse> courseModel =
            new RowTableModel<TeacherCourse>("Code", "Course", "Intake", "Section", "Part",
                    "Classes") {
                @Override
                protected Object value(TeacherCourse row, int column) {
                    return switch (column) {
                        case 0 -> row.offering().courseCode();
                        case 1 -> row.offering().courseTitle();
                        case 2 -> row.offering().intakeName() + " · S" + row.offering().semester();
                        case 3 -> row.offering().sectionName();
                        case 4 -> new AdminUI.Pill(UIUtils.sessionLabel(row.sessionType()),
                                "LAB".equals(row.sessionType()) ? UIUtils.LAB : UIUtils.THEORY);
                        default -> row.scheduledClasses();
                    };
                }
            };
    private final JTable table = AdminUI.table(model);
    private final PlaceholderField search = AdminUI.search("Search teachers…");
    private final JLabel detailName = AdminUI.heading("Select a teacher");
    private final JLabel detailInfo = AdminUI.muted(" ");
    private final CustomButton add = new CustomButton("Add teacher");
    private final CustomButton edit = CustomButton.secondary("Edit");
    private final CustomButton delete = new CustomButton("Delete", UIUtils.DANGER);
    private final CustomButton reassign = CustomButton.secondary("Reassign…");
    private final CustomButton timetable = new CustomButton("Weekly timetable");
    private int detailRequest;

    public TeachersPage(AdminContext context) {
        super(context, "Teachers", "Who teaches what");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(add);
        addAction(edit);
        addAction(reassign);
        addAction(delete);
        addAction(refresh);
        guard(timetable);

        AdminUI.searchable(table, model, search);
        AdminUI.widths(table, 280, 100, 110);
        AdminUI.emptyText(table, "No teachers match. Use \"Add teacher\" to create one.");
        JPanel left = AdminUI.transparent(new BorderLayout(0, 10));
        left.add(search, BorderLayout.NORTH);
        left.add(AdminUI.scroll(table), BorderLayout.CENTER);

        JTable courses = AdminUI.table(courseModel);
        AdminUI.widths(courses, 90, 220, 90, 120, 80, 70);
        AdminUI.emptyText(courses, "No course parts assigned. Assign teachers under "
                + "Offerings & Teachers.");
        JPanel detail = AdminUI.transparent(new BorderLayout(0, 10));
        JPanel heading = AdminUI.transparent(new BorderLayout(0, 4));
        heading.add(detailName, BorderLayout.NORTH);
        heading.add(detailInfo, BorderLayout.CENTER);
        heading.add(AdminUI.rightRow(timetable), BorderLayout.EAST);
        detail.add(heading, BorderLayout.NORTH);
        JPanel coursesBox = AdminUI.transparent(new BorderLayout(0, 6));
        coursesBox.add(AdminUI.caption("Assigned courses"), BorderLayout.NORTH);
        coursesBox.add(AdminUI.scroll(courses), BorderLayout.CENTER);
        detail.add(coursesBox, BorderLayout.CENTER);

        JPanel body = AdminUI.transparent(new GridLayout(1, 2, 14, 0));
        body.add(AdminUI.card(left, 14));
        body.add(AdminUI.card(detail, 14));
        setBody(body);

        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                if (!event.getValueIsAdjusting()) {
                    showDetails();
                }
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && selected() != null) {
                    editTeacher();
                }
            }
        });
        add.addActionListener(listener(0));
        edit.addActionListener(listener(1));
        delete.addActionListener(listener(2));
        reassign.addActionListener(listener(3));
        refresh.addActionListener(listener(4));
        timetable.addActionListener(listener(5));
        updateGuarded();
    }

    private ActionListener listener(int action) {
        return new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                switch (action) {
                    case 0 -> addTeacher();
                    case 1 -> editTeacher();
                    case 2 -> deleteTeacher();
                    case 3 -> reassignTeacher();
                    case 4 -> refresh();
                    default -> {
                        TeacherSummary row = selected();
                        if (row != null) {
                            context.showPage("teacher-timetable", row.teacher().id());
                        }
                    }
                }
            }
        };
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == edit || component == delete || component == reassign
                || component == timetable) {
            return selected() != null;
        }
        return true;
    }

    private TeacherSummary selected() {
        return AdminUI.selected(table, model);
    }

    @Override
    public void refresh() {
        Integer keep = selected() == null ? null : selected().teacher().id();
        run("Loading teachers…", new Job<ArrayList<TeacherSummary>>() {
            @Override
            public ArrayList<TeacherSummary> call() throws Exception {
                return context.portal().teachers().summaries();
            }
        }, new Then<ArrayList<TeacherSummary>>() {
            @Override
            public void accept(ArrayList<TeacherSummary> rows) {
                model.setRows(rows);
                setSubtitle(UIUtils.count(rows.size(), "teacher"));
                if (keep != null) {
                    select(keep);
                }
                showDetails();
            }
        });
    }

    private void select(int teacherId) {
        for (int i = 0; i < table.getRowCount(); i++) {
            TeacherSummary row = model.row(table.convertRowIndexToModel(i));
            if (row.teacher().id() == teacherId) {
                table.setRowSelectionInterval(i, i);
                table.scrollRectToVisible(table.getCellRect(i, 0, true));
                return;
            }
        }
    }

    private void showDetails() {
        updateGuarded();
        TeacherSummary row = selected();
        int request = ++detailRequest;
        if (row == null) {
            detailName.setText("Select a teacher");
            detailInfo.setText("Their assigned courses appear here.");
            courseModel.setRows(new ArrayList<>());
            return;
        }
        Teacher teacher = row.teacher();
        detailName.setText(teacher.name());
        detailInfo.setText(UIUtils.count(row.assignedCourses(), "course part")
                + "  ·  " + UIUtils.count(row.weeklyClasses(), "weekly class")
                + (teacher.isPlaceholder() ? "  ·  placeholder for unassigned classes" : ""));
        run("Loading assigned courses…", new Job<ArrayList<TeacherCourse>>() {
            @Override
            public ArrayList<TeacherCourse> call() throws Exception {
                return context.portal().teachers().courses(teacher.id());
            }
        }, new Then<ArrayList<TeacherCourse>>() {
            @Override
            public void accept(ArrayList<TeacherCourse> rows) {
                if (request == detailRequest) {
                    courseModel.setRows(rows);
                }
            }
        });
    }

    private void addTeacher() {
        JTextField name = AdminUI.field(24);
        FormDialog form = new FormDialog(context, "Add teacher", "Add teacher");
        form.addField("Teacher name", name);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                context.portal().teachers().create(name.getText());
                return "Teacher " + name.getText().trim() + " added.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }

    private void editTeacher() {
        TeacherSummary row = selected();
        if (row == null) {
            return;
        }
        JTextField name = AdminUI.field(24);
        name.setText(row.teacher().name());
        FormDialog form = new FormDialog(context, "Edit teacher", "Save changes");
        form.addField("Teacher name", name);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                context.portal().teachers().rename(row.teacher().id(), name.getText());
                return "Teacher saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }

    private void deleteTeacher() {
        TeacherSummary row = selected();
        if (row == null) {
            return;
        }
        if (row.assignedCourses() > 0 || row.weeklyClasses() > 0) {
            AdminDialogs.message(context.window(), "Teacher still teaching",
                    row.teacher().name() + " has " + UIUtils.count(row.assignedCourses(), "assigned course part")
                            + " and " + UIUtils.count(row.weeklyClasses(), "weekly class") + ".\n\nUse \"Reassign…\" to hand them to another "
                            + "teacher, or remove them under Offerings and Timetable Slots, "
                            + "before deleting.", true);
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Delete teacher",
                "Delete " + row.teacher().name() + "? "
                        + "This cannot be undone.", "Delete", true)) {
            return;
        }
        run("Deleting teacher…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().teachers().delete(row.teacher().id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success(row.teacher().name() + " deleted.");
                refresh();
            }
        });
    }

    private void reassignTeacher() {
        TeacherSummary row = selected();
        if (row == null) {
            return;
        }
        JComboBox<Teacher> target = AdminUI.combo();
        for (TeacherSummary other : model.rows()) {
            if (other.teacher().id() != row.teacher().id()) {
                target.addItem(other.teacher());
            }
        }
        FormDialog form = new FormDialog(context, "Reassign " + row.teacher().name(),
                "Reassign all");
        form.addWide(AdminDialogs.text("Every course part and weekly class of "
                + row.teacher().name() + " (" + UIUtils.count(row.assignedCourses(), "part") + ", "
                + UIUtils.count(row.weeklyClasses(), "class") + ") moves to the teacher you choose. The "
                + "change is refused if the new teacher is busy at any of those times."));
        form.addField("New teacher", target);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                Teacher to = (Teacher) target.getSelectedItem();
                if (to == null) {
                    throw new service.admin.ValidationException("Choose a teacher.");
                }
                int moved = context.portal().teachers().reassignAll(row.teacher().id(), to.id());
                return UIUtils.count(moved, "class") + " and all assignments moved to " + to.name() + ".";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }
}
