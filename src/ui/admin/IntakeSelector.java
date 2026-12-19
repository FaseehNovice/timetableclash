package ui.admin;

import datastructures.ArrayList;
import model.Intake;
import model.Program;
import ui.UIUtils;

import javax.swing.JComboBox;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// Program → intake → semester pickers, laid out like the optimizer's
// session/year pickers (caption row above combo row). Choosing an intake
// selects the semester it is in now. Shows program names, never raw ids.
public final class IntakeSelector extends JPanel {
    private final JComboBox<Program> program = AdminUI.combo();
    private final JComboBox<Intake> intake = AdminUI.combo();
    private final JComboBox<SemesterChoice> semester = AdminUI.combo();
    private final boolean allowAllSemesters;
    private ArrayList<Intake> intakes = new ArrayList<>();
    private Runnable listener;
    private boolean updating;
    private final boolean withSemester;

    private record SemesterChoice(int number, boolean current) {
        @Override
        public String toString() {
            if (number == 0) {
                return "All semesters";
            }
            return "Semester " + number;
        }
    }

    public IntakeSelector(boolean allowAllSemesters) {
        this(allowAllSemesters, true);
    }

    // withSemester false: only program and intake; semester() is then the
    // intake's current semester (the one its timetable is for).
    public IntakeSelector(boolean allowAllSemesters, boolean withSemester) {
        super(new GridLayout(2, withSemester ? 3 : 2, 10, 4));
        this.allowAllSemesters = allowAllSemesters;
        this.withSemester = withSemester;
        setOpaque(false);
        add(AdminUI.caption("Program"));
        add(AdminUI.caption("Intake"));
        if (withSemester) {
            add(AdminUI.caption("Semester"));
        }
        add(program);
        add(intake);
        if (withSemester) {
            add(semester);
        }
        for (JComboBox<?> combo : new JComboBox<?>[] {program, intake, semester}) {
            combo.setPreferredSize(new Dimension(185, 32));
        }
        setMaximumSize(new Dimension(700, 62));
        intake.setRenderer(new javax.swing.plaf.basic.BasicComboBoxRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList list,
                    Object value, int index, boolean selected, boolean focus) {
                java.awt.Component c = super.getListCellRendererComponent(list, value, index,
                        selected, focus);
                if (value instanceof Intake i) {
                    setText(i.name() + "  ·  semester " + i.currentSemester());
                }
                setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 8, 4, 8));
                setBackground(selected ? UIUtils.PRIMARY : UIUtils.SURFACE);
                setForeground(UIUtils.TEXT);
                return c;
            }
        });

        program.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updating) {
                    fillIntakes(null);
                    changed();
                }
            }
        });
        intake.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updating) {
                    fillSemesters(0);
                    changed();
                }
            }
        });
        semester.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!updating) {
                    changed();
                }
            }
        });
    }

    public void setListener(Runnable value) {
        listener = value;
    }

    // Keeps the current choice when it still exists.
    public void setData(ArrayList<Program> programs, ArrayList<Intake> allIntakes) {
        Program oldProgram = (Program) program.getSelectedItem();
        Intake oldIntake = (Intake) intake.getSelectedItem();
        int oldSemester = semester();
        intakes = allIntakes.copy();
        updating = true;
        program.removeAllItems();
        for (Program p : programs) {
            program.addItem(p);
            if (oldProgram != null && p.id() == oldProgram.id()) {
                program.setSelectedItem(p);
            }
        }
        updating = false;
        fillIntakes(oldIntake);
        if (oldIntake != null && selectedIntake() != null
                && selectedIntake().id() == oldIntake.id()) {
            fillSemesters(oldSemester);
        }
    }

    // Selects an intake (and its program) by id; semester 0 = its current one.
    public void select(int intakeId, int semesterNumber) {
        for (Intake i : intakes) {
            if (i.id() != intakeId) {
                continue;
            }
            updating = true;
            for (int p = 0; p < program.getItemCount(); p++) {
                if (program.getItemAt(p).id() == i.programId()) {
                    program.setSelectedIndex(p);
                }
            }
            updating = false;
            fillIntakes(i);
            fillSemesters(semesterNumber);
            return;
        }
    }

    public Intake selectedIntake() {
        return (Intake) intake.getSelectedItem();
    }

    // 0 = every semester.
    public int semester() {
        if (!withSemester) {
            return selectedIntake() == null ? -1 : selectedIntake().currentSemester();
        }
        SemesterChoice choice = (SemesterChoice) semester.getSelectedItem();
        return choice == null ? -1 : choice.number();
    }

    private void fillIntakes(Intake keep) {
        Program chosen = (Program) program.getSelectedItem();
        updating = true;
        intake.removeAllItems();
        for (Intake i : intakes) {
            if (chosen != null && i.programId() == chosen.id()) {
                intake.addItem(i);
                if (keep != null && keep.id() == i.id()) {
                    intake.setSelectedItem(i);
                }
            }
        }
        updating = false;
        fillSemesters(0);
    }

    private void fillSemesters(int keep) {
        Intake chosen = selectedIntake();
        updating = true;
        semester.removeAllItems();
        if (chosen != null) {
            if (allowAllSemesters) {
                semester.addItem(new SemesterChoice(0, false));
            }
            for (int s = 1; s <= 8; s++) {
                SemesterChoice choice = new SemesterChoice(s, s == chosen.currentSemester());
                semester.addItem(choice);
                if ((keep > 0 && s == keep) || (keep <= 0 && choice.current())) {
                    semester.setSelectedItem(choice);
                }
            }
        }
        updating = false;
    }

    private void changed() {
        if (listener != null) {
            listener.run();
        }
    }
}
