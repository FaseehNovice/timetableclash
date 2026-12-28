package ui.admin;

import datastructures.ArrayList;
import model.Intake;
import model.Program;
import model.ProgramSummary;
import service.admin.Inputs;
import service.admin.ValidationException;
import ui.UIUtils;
import ui.components.CustomButton;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Year;

public final class ProgramsPage extends AdminPage {
    private static final Object ALL = "All programs";

    private final RowTableModel<ProgramSummary> programModel =
            new RowTableModel<ProgramSummary>("ID", "Program", "Intakes") {
                @Override
                protected Object value(ProgramSummary row, int column) {
                    return switch (column) {
                        case 0 -> row.program().id();
                        case 1 -> row.program().name();
                        default -> row.intakeCount();
                    };
                }
            };
    private final RowTableModel<Intake> intakeModel =
            new RowTableModel<Intake>("ID", "Program", "Intake", "Year", "Current semester") {
                @Override
                protected Object value(Intake row, int column) {
                    return switch (column) {
                        case 0 -> row.id();
                        case 1 -> row.programName();
                        case 2 -> row.name();
                        case 3 -> row.year();
                        default -> "Semester " + row.currentSemester();
                    };
                }
            };
    private final JTable programs = AdminUI.table(programModel);
    private final JTable intakes = AdminUI.table(intakeModel);
    private final TableRowSorter<RowTableModel<Intake>> intakeSorter =
            new TableRowSorter<>(intakeModel);
    private final JComboBox<Object> programFilter = AdminUI.combo();
    private final CustomButton addProgram = new CustomButton("Add");
    private final CustomButton editProgram = CustomButton.secondary("Edit");
    private final CustomButton deleteProgram = new CustomButton("Delete", UIUtils.DANGER);
    private final CustomButton addIntake = new CustomButton("Add");
    private final CustomButton editIntake = CustomButton.secondary("Edit");
    private final CustomButton deleteIntake = new CustomButton("Delete", UIUtils.DANGER);
    private boolean updatingFilter;

    public ProgramsPage(AdminContext context) {
        super(context, "Programs & Intakes", "Degree programs and their intakes");
        CustomButton refresh = CustomButton.secondary("Refresh");
        addAction(refresh);
        for (JComponent button : new JComponent[] {addProgram, editProgram, deleteProgram,
                addIntake, editIntake, deleteIntake}) {
            guard(button);
        }
        intakes.setRowSorter(intakeSorter);
        AdminUI.widths(programs, 60, 0, 80);
        AdminUI.widths(intakes, 60, 0, 80, 70, 140);
        AdminUI.emptyText(programs, "No programs yet. Use \"Add\".");
        AdminUI.emptyText(intakes, "No intakes for this program yet.");

        JPanel intakeTools = AdminUI.rightRow(programFilter, addIntake, editIntake, deleteIntake);
        JPanel body = AdminUI.transparent(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        c.weightx = 0.4;
        c.insets = new Insets(0, 0, 0, 14);
        body.add(AdminUI.section("Programs", AdminUI.rightRow(addProgram, editProgram,
                deleteProgram), AdminUI.scroll(programs)), c);
        c.weightx = 0.6;
        c.insets = new Insets(0, 0, 0, 0);
        JPanel intakeBox = AdminUI.transparent(new BorderLayout(0, 8));
        intakeBox.add(AdminUI.scroll(intakes), BorderLayout.CENTER);
        intakeBox.add(AdminUI.muted("Intake names are FA or SP plus the year's last two digits "
                + "(FA24 = Fall 2024). Current semester is 1–8."), BorderLayout.SOUTH);
        body.add(AdminUI.section("Intakes", intakeTools, intakeBox), c);
        setBody(body);

        programFilter.setPreferredSize(new java.awt.Dimension(210, 32));
        programFilter.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updatingFilter) {
                    applyFilter();
                }
            }
        });
        ListSelectionListener selection = new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent event) {
                updateGuarded();
            }
        };
        programs.getSelectionModel().addListSelectionListener(selection);
        intakes.getSelectionModel().addListSelectionListener(selection);
        programs.addMouseListener(doubleClick(1));
        intakes.addMouseListener(doubleClick(4));
        refresh.addActionListener(listener(6));
        addProgram.addActionListener(listener(0));
        editProgram.addActionListener(listener(1));
        deleteProgram.addActionListener(listener(2));
        addIntake.addActionListener(listener(3));
        editIntake.addActionListener(listener(4));
        deleteIntake.addActionListener(listener(5));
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
                    case 0 -> programForm(null);
                    case 1 -> {
                        ProgramSummary row = AdminUI.selected(programs, programModel);
                        if (row != null) {
                            programForm(row);
                        }
                    }
                    case 2 -> deleteProgram();
                    case 3 -> intakeForm(null);
                    case 4 -> {
                        Intake row = AdminUI.selected(intakes, intakeModel);
                        if (row != null) {
                            intakeForm(row);
                        }
                    }
                    case 5 -> deleteIntake();
                    default -> refresh();
                }
            }
        };
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == editProgram || component == deleteProgram) {
            return AdminUI.selected(programs, programModel) != null;
        }
        if (component == editIntake || component == deleteIntake) {
            return AdminUI.selected(intakes, intakeModel) != null;
        }
        if (component == addIntake) {
            return programModel.getRowCount() > 0;
        }
        return true;
    }

    @Override
    public void refresh() {
        run("Loading programs and intakes…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {context.portal().academics().programs(),
                        context.portal().academics().intakes()};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                ArrayList<ProgramSummary> programRows = (ArrayList<ProgramSummary>) value[0];
                programModel.setRows(programRows);
                intakeModel.setRows((ArrayList<Intake>) value[1]);
                Object chosen = programFilter.getSelectedItem();
                updatingFilter = true;
                programFilter.removeAllItems();
                programFilter.addItem(ALL);
                for (ProgramSummary row : programRows) {
                    programFilter.addItem(row.program());
                    if (chosen instanceof Program p && p.id() == row.program().id()) {
                        chosen = row.program();
                    }
                }
                programFilter.setSelectedItem(chosen == null ? ALL : chosen);
                updatingFilter = false;
                applyFilter();
                setSubtitle(UIUtils.count(programRows.size(), "program") + "  ·  " + UIUtils.count(intakeModel.getRowCount(), "intake"));
                updateGuarded();
            }
        });
    }

    private void applyFilter() {
        Object chosen = programFilter.getSelectedItem();
        if (!(chosen instanceof Program program)) {
            intakeSorter.setRowFilter(null);
            return;
        }
        intakeSorter.setRowFilter(new RowFilter<RowTableModel<Intake>, Integer>() {
            @Override
            public boolean include(Entry<? extends RowTableModel<Intake>, ? extends Integer> e) {
                return e.getModel().row(e.getIdentifier()).programId() == program.id();
            }
        });
    }

    private int nextProgramId() {
        int max = 0;
        for (ProgramSummary row : programModel.rows()) {
            max = Math.max(max, row.program().id());
        }
        return max + 1;
    }

    private int nextIntakeId() {
        int max = 0;
        for (Intake row : intakeModel.rows()) {
            max = Math.max(max, row.id());
        }
        return max + 1;
    }

    private void programForm(ProgramSummary existing) {
        boolean isNew = existing == null;
        JTextField id = AdminUI.field(8);
        JTextField name = AdminUI.field(28);
        id.setText(String.valueOf(isNew ? nextProgramId() : existing.program().id()));
        id.setEnabled(isNew);
        if (!isNew) {
            name.setText(existing.program().name());
        }
        FormDialog form = new FormDialog(context, isNew ? "Add program" : "Edit program",
                isNew ? "Add program" : "Save changes");
        form.addField("Program ID", id);
        form.addField("Program name", name);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                int programId = Inputs.integer(id.getText(), "Program ID");
                if (isNew) {
                    context.portal().academics().createProgram(programId, name.getText());
                    return "Program added.";
                }
                context.portal().academics().renameProgram(programId, name.getText());
                return "Program saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }

    private void deleteProgram() {
        ProgramSummary row = AdminUI.selected(programs, programModel);
        if (row == null) {
            return;
        }
        if (row.intakeCount() > 0) {
            AdminDialogs.message(context.window(), "Program in use", row.program().name()
                    + " still has " + UIUtils.count(row.intakeCount(), "intake") + ". Delete or move those "
                    + "intakes first.", true);
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Delete program", "Delete "
                + row.program().name() + "? This cannot be undone.", "Delete", true)) {
            return;
        }
        run("Deleting program…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().academics().deleteProgram(row.program().id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success(row.program().name() + " deleted.");
                refresh();
            }
        });
    }

    private void intakeForm(Intake existing) {
        boolean isNew = existing == null;
        JTextField id = AdminUI.field(8);
        JComboBox<Program> program = AdminUI.combo();
        for (ProgramSummary row : programModel.rows()) {
            program.addItem(row.program());
        }
        JTextField name = AdminUI.field(8);
        JTextField year = AdminUI.field(6);
        JComboBox<Integer> semester = AdminUI.combo();
        for (int s = 1; s <= 8; s++) {
            semester.addItem(s);
        }
        if (isNew) {
            id.setText(String.valueOf(nextIntakeId()));
            int now = Year.now().getValue();
            year.setText(String.valueOf(now));
            name.setText("FA" + String.format("%02d", now % 100));
            if (programFilter.getSelectedItem() instanceof Program p) {
                program.setSelectedItem(p);
            }
        } else {
            id.setText(String.valueOf(existing.id()));
            id.setEnabled(false);
            for (int i = 0; i < program.getItemCount(); i++) {
                if (program.getItemAt(i).id() == existing.programId()) {
                    program.setSelectedIndex(i);
                }
            }
            name.setText(existing.name());
            year.setText(String.valueOf(existing.year()));
            semester.setSelectedItem(existing.currentSemester());
        }
        FormDialog form = new FormDialog(context, isNew ? "Add intake" : "Edit intake",
                isNew ? "Add intake" : "Save changes");
        form.addField("Intake ID", id);
        form.addField("Program", program);
        form.addField("Intake name", name);
        form.addField("Intake year", year);
        form.addField("Current semester", semester);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                Program chosen = (Program) program.getSelectedItem();
                if (chosen == null) {
                    throw new ValidationException("Choose a program.");
                }
                int intakeId = Inputs.integer(id.getText(), "Intake ID");
                int intakeYear = Inputs.integer(year.getText(), "Intake year");
                context.portal().academics().saveIntake(isNew, intakeId, chosen.id(),
                        name.getText(), intakeYear, (Integer) semester.getSelectedItem());
                return "Intake " + name.getText().trim().toUpperCase() + " saved.";
            }
        });
        if (form.open()) {
            success(form.resultMessage());
            refresh();
        }
    }

    private void deleteIntake() {
        Intake row = AdminUI.selected(intakes, intakeModel);
        if (row == null) {
            return;
        }
        if (!AdminDialogs.confirm(context.window(), "Delete intake", "Delete intake "
                + row.name() + " of " + row.programName() + "? Intakes that still have a "
                + "curriculum, offerings or timetable classes are kept.", "Delete", true)) {
            return;
        }
        run("Deleting intake…", new Job<Void>() {
            @Override
            public Void call() throws Exception {
                context.portal().academics().deleteIntake(row.id());
                return null;
            }
        }, new Then<Void>() {
            @Override
            public void accept(Void value) {
                success("Intake " + row.name() + " deleted.");
                refresh();
            }
        });
    }
}
