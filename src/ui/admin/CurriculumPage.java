package ui.admin;

import datastructures.ArrayList;
import model.Course;
import model.CurriculumEntry;
import model.Intake;
import model.Program;
import model.ProgramSummary;
import service.admin.ValidationException;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.PlaceholderField;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

// Which courses an intake studies in each semester, and whether they are
// compulsory or electives.
public final class CurriculumPage extends AdminPage {
    private final IntakeSelector selector = new IntakeSelector(true);
    private final RowTableModel<CurriculumEntry> model =
            new RowTableModel<CurriculumEntry>("Semester", "Code", "Title", "Credit hours",
                    "Type", "Offered sections") {
                @Override
                protected Object value(CurriculumEntry row, int column) {
                    return switch (column) {
                        case 0 -> row.semester();
                        case 1 -> row.course().code();
                        case 2 -> row.course().title();
                        case 3 -> row.course().creditHours();
                        case 4 -> row.course().compulsory()
                                ? "Compulsory" : "Elective";
                        default -> row.offeringCount() == 0
                                ? new AdminUI.Pill("Not offered", UIUtils.MUTED)
                                : (Object) row.offeringCount();
                    };
                }
            };
    private final JTable table = AdminUI.table(model);
    private final PlaceholderField search = AdminUI.search("Search this curriculum…");
    private final JLabel summary = AdminUI.muted(" ");
    private final CustomButton add = new CustomButton("Add course");
    private final CustomButton edit = CustomButton.secondary("Change semester / type");
    private final CustomButton remove = new CustomButton("Remove", UIUtils.DANGER);
    private int loadRequest;
    private Object pendingSelection;

    public CurriculumPage(AdminContext context) {
        super(context, "Curriculum", "Courses per intake and semester");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(add);
        addAction(edit);
        addAction(remove);
        addAction(refresh);

        AdminUI.searchable(table, model, search);
        AdminUI.widths(table, 80, 110, 0, 100, 130, 130);
        AdminUI.emptyText(table, "No courses in this semester. Use \"Add course\".");

        JPanel filters = AdminUI.transparent(new BorderLayout(14, 0));
        filters.add(selector, BorderLayout.WEST);
        // Same two-row grid as the pickers, so the labels and fields line up.
        search.setPreferredSize(new Dimension(220, 32));
        JPanel searchBox = AdminUI.transparent(new java.awt.GridLayout(2, 1, 0, 4));
        searchBox.add(AdminUI.caption("Search"));
        searchBox.add(search);
        filters.add(searchBox, BorderLayout.EAST);

        JPanel content = AdminUI.transparent(new BorderLayout(0, 10));
        content.add(filters, BorderLayout.NORTH);
        content.add(AdminUI.scroll(table), BorderLayout.CENTER);
        content.add(summary, BorderLayout.SOUTH);
        setBody(AdminUI.card(content, 14));

        selector.setListener(new Runnable() {
            @Override
            public void run() {
                loadEntries();
            }
        });
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                updateGuarded();
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    editEntry();
                }
            }
        });
        add.addActionListener(listener(0));
        edit.addActionListener(listener(1));
        remove.addActionListener(listener(2));
        refresh.addActionListener(listener(3));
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
                    case 0 -> addEntry();
                    case 1 -> editEntry();
                    case 2 -> removeEntry();
                    default -> refresh();
                }
            }
        };
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == edit || component == remove) {
            return AdminUI.selected(table, model) != null;
        }
        if (component == add) {
            return selector.selectedIntake() != null;
        }
        return true;
    }

    @Override
    public void onShow(Object argument) {
        pendingSelection = argument;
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
                if (pendingSelection instanceof Intake intake) {
                    selector.select(intake.id(), 0);
                }
                pendingSelection = null;
                loadEntries();
            }
        });
    }

    private void loadEntries() {
        Intake intake = selector.selectedIntake();
        int semester = selector.semester();
        int request = ++loadRequest;
        updateGuarded();
        if (intake == null || semester < 0) {
            model.setRows(new ArrayList<>());
            summary.setText("Add a program and an intake first (Programs & Intakes).");
            return;
        }
        run("Loading curriculum…", new Job<ArrayList<CurriculumEntry>>() {
            @Override
            public ArrayList<CurriculumEntry> call() throws Exception {
                return context.portal().curriculum().entries(intake.id(), semester);
            }
        }, new Then<ArrayList<CurriculumEntry>>() {
            @Override
            public void accept(ArrayList<CurriculumEntry> rows) {
                if (request != loadRequest) {
                    return;
                }
                model.setRows(rows);
                int credits = 0;
                int compulsory = 0;
                for (CurriculumEntry row : rows) {
                    credits += row.course().creditHours();
                    if (row.course().compulsory()) {
                        compulsory++;
                    }
                }
                String scope = semester == 0 ? "all semesters" : "semester " + semester;
                summary.setText(rows.isEmpty()
                        ? "No courses in " + scope + " of " + intake.name() + " yet. Use "
                        + "\"Add course\"."
                        : intake.name() + ", " + scope + ":  " + rows.size() + " course(s)  ·  "
                        + credits + " credit hours  ·  " + compulsory + " compulsory  ·  "
                        + (rows.size() - compulsory) + " elective");
                setSubtitle(intake.name() + "  ·  semester " + intake.currentSemester());
                updateGuarded();
            }
        });
    }

    private void addEntry() {
        Intake intake = selector.selectedIntake();
        if (intake == null) {
            return;
        }
        run("Loading courses…", new Job<ArrayList<Course>>() {
            @Override
            public ArrayList<Course> call() throws Exception {
                return context.portal().curriculum().coursesOutside(intake.id());
            }
        }, new Then<ArrayList<Course>>() {
            @Override
            public void accept(ArrayList<Course> courses) {
                if (courses.isEmpty()) {
                    AdminDialogs.message(context.window(), "Nothing to add", "Every course is "
                            + "already in the curriculum of " + intake.name() + ".", false);
                    return;
                }
                openAddForm(intake, courses);
            }
        });
    }

    private void openAddForm(Intake intake, ArrayList<Course> courses) {
        JComboBox<CourseChoice> course = AdminUI.combo();
        for (Course c : courses) {
            course.addItem(new CourseChoice(c));
        }
        JComboBox<Integer> semester = semesterCombo(selector.semester() > 0
                ? selector.semester() : intake.currentSemester());
        JCheckBox compulsory = AdminUI.checkBox("Compulsory (untick for an elective)");
        compulsory.setSelected(true);
        FormDialog form = new FormDialog(context, "Add course to " + intake.name(),
                "Add to curriculum");
        form.addField("Course", course);
        form.addField("Semester", semester);
        form.addField("Type", compulsory);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                CourseChoice choice = (CourseChoice) course.getSelectedItem();
                if (choice == null) {
                    throw new ValidationException("Choose a course.");
                }
                int s = (Integer) semester.getSelectedItem();
                context.portal().curriculum().add(intake.id(), choice.course().id(), s,
                        compulsory.isSelected());
                return choice.course().code() + " added to semester " + s + " of "
                        + intake.name() + ".";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            loadEntries();
        }
    }

    private void editEntry() {
        CurriculumEntry row = AdminUI.selected(table, model);
        Intake intake = selector.selectedIntake();
        if (row == null || intake == null) {
            return;
        }
        JComboBox<Integer> semester = semesterCombo(row.semester());
        JCheckBox compulsory = AdminUI.checkBox("Compulsory (untick for an elective)");
        compulsory.setSelected(row.course().compulsory());
        FormDialog form = new FormDialog(context, row.course().code() + " in " + intake.name(),
                "Save changes");
        form.addWide(AdminUI.muted(row.course().title()));
        form.addField("Semester", semester);
        form.addField("Type", compulsory);
        if (row.offeringCount() > 0) {
            form.addWide(AdminUI.muted("Offered to " + row.offeringCount() + " section(s): the "
                    + "semester can only change after those offerings are withdrawn."));
        }
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                context.portal().curriculum().update(intake.id(), row.course().id(),
                        (Integer) semester.getSelectedItem(), compulsory.isSelected());
                return row.course().code() + " saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            loadEntries();
        }
    }

    private void removeEntry() {
        CurriculumEntry row = AdminUI.selected(table, model);
        Intake intake = selector.selectedIntake();
        if (row == null || intake == null) {
            return;
        }
        if (row.offeringCount() > 0) {
            AdminDialogs.message(context.window(), "Course is offered", row.course().code()
                    + " is offered to " + row.offeringCount() + " section(s) of "
                    + intake.name() + ". Withdraw those offerings (Offerings & Teachers) "
                    + "before removing it from the curriculum.", true);
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Remove from curriculum", "Remove "
                + row.course().code() + " – " + row.course().title() + " from semester "
                + row.semester() + " of " + intake.name() + "? The course itself is kept.",
                "Remove", true)) {
            return;
        }
        run("Removing course…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().curriculum().remove(intake.id(), row.course().id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success(row.course().code() + " removed from " + intake.name() + ".");
                loadEntries();
            }
        });
    }

    private static JComboBox<Integer> semesterCombo(int selected) {
        JComboBox<Integer> combo = AdminUI.combo();
        for (int s = 1; s <= 8; s++) {
            combo.addItem(s);
        }
        combo.setSelectedItem(selected);
        return combo;
    }

    private record CourseChoice(Course course) {
        @Override
        public String toString() {
            return course.code() + "  ·  " + course.title() + "  (" + course.creditHours()
                    + " CH)";
        }
    }
}
