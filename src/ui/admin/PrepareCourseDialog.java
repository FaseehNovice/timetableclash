package ui.admin;

import datastructures.ArrayList;
import model.Course;
import model.CourseOffering;
import model.Intake;
import model.LabTheory;
import model.Teacher;

import javax.swing.JComboBox;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// "Set up for scheduling": everything a catalogue course needs before its
// classes can be placed on the timetable, in one form and one transaction:
// the intake and semester (curriculum), the section (offering) and a
// teacher for each lab/theory part (assignments).
final class PrepareCourseDialog {
    private record IntakeChoice(Intake intake) {
        @Override
        public String toString() {
            return intake.programName() + "  ·  " + intake.name() + "  (now in semester "
                    + intake.currentSemester() + ")";
        }
    }

    private final AdminContext context;
    private final Course course;
    private final ArrayList<LabTheory> parts;
    private final JComboBox<IntakeChoice> intake = AdminUI.combo();
    private final JComboBox<Integer> semester = AdminUI.combo();
    private final JComboBox<String> type = AdminUI.combo();
    private final JTextField section = AdminUI.field(20);
    private final JTextArea hint = AdminDialogs.text(" ");
    private final ArrayList<JComboBox<Teacher>> pickers = new ArrayList<>();
    private ArrayList<String> sections = new ArrayList<>();
    private CourseOffering result;
    private int sectionRequest;

    PrepareCourseDialog(AdminContext context, Course course, ArrayList<LabTheory> parts,
                        ArrayList<Intake> intakes, ArrayList<Teacher> teachers) {
        this.context = context;
        this.course = course;
        this.parts = parts;
        for (Intake i : intakes) {
            intake.addItem(new IntakeChoice(i));
        }
        for (int s = 1; s <= 8; s++) {
            semester.addItem(s);
        }
        type.addItem("Compulsory");
        type.addItem("Elective");
        for (int i = 0; i < parts.size(); i++) {
            JComboBox<Teacher> picker = AdminUI.combo();
            for (Teacher t : teachers) {
                picker.addItem(t);
            }
            picker.setSelectedIndex(-1);
            pickers.add(picker);
        }
        hint.setForeground(ui.UIUtils.MUTED);
        intake.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                intakeChanged();
            }
        });
        semester.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                updateHint();
            }
        });
    }

    // Shows the form; the offering it saved, or null when cancelled.
    CourseOffering open() {
        FormDialog form = new FormDialog(context, "Set up for scheduling · " + course.code(),
                "Save and schedule");
        form.addField("Intake", intake);
        form.addField("Semester", semester);
        form.addField("Course type", type);
        form.addField("Section", section);
        for (int i = 0; i < parts.size(); i++) {
            LabTheory part = parts.get(i);
            form.addField((part.isLab() ? "Lab" : "Theory") + " teacher  ("
                    + part.durationMinutes() + " min × " + part.sessionsPerWeek() + ")",
                    pickers.get(i));
        }
        form.addWide(hint);
        form.onSubmit(new FormDialog.Submit() {
            @Override
            public String run() throws Exception {
                return save();
            }
        });
        intakeChanged();
        return form.open() ? result : null;
    }

    private Intake chosenIntake() {
        IntakeChoice choice = (IntakeChoice) intake.getSelectedItem();
        return choice == null ? null : choice.intake();
    }

    // A new intake: its current semester, and its sections (loaded in the
    // background) as the suggestion.
    private void intakeChanged() {
        Intake chosen = chosenIntake();
        if (chosen == null) {
            return;
        }
        semester.setSelectedItem(chosen.currentSemester());
        section.setText(chosen.name() + "-A");
        sections = new ArrayList<>();
        updateHint();
        int request = ++sectionRequest;
        new SwingWorker<ArrayList<String>, Void>() {
            @Override
            protected ArrayList<String> doInBackground() throws Exception {
                return context.portal().offerings().sections(chosen.id());
            }

            @Override
            protected void done() {
                if (request != sectionRequest) {
                    return;
                }
                try {
                    sections = get();
                    for (String s : sections) {
                        if (s.indexOf(' ') < 0) {
                            section.setText(s);
                            break;
                        }
                    }
                    updateHint();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    hint.setText(service.admin.AdminErrors.describe(ex));
                }
            }
        }.execute();
    }

    private void updateHint() {
        Intake chosen = chosenIntake();
        Integer number = (Integer) semester.getSelectedItem();
        if (chosen == null || number == null) {
            return;
        }
        StringBuilder text = new StringBuilder();
        if (!sections.isEmpty()) {
            text.append("Existing sections of ").append(chosen.name()).append(": ");
            for (int i = 0; i < sections.size(); i++) {
                text.append(i == 0 ? "" : ", ").append(sections.get(i));
            }
            text.append(".\n");
        }
        if (number == chosen.currentSemester()) {
            text.append("Students of ").append(chosen.name()).append(" will see ")
                    .append(course.code()).append(" in the optimizer once its classes are "
                    + "scheduled.");
        } else {
            text.append(chosen.name()).append(" is in semester ")
                    .append(chosen.currentSemester()).append(", so the optimizer will not list ")
                    .append(course.code()).append(" as a semester ").append(number)
                    .append(" course until the intake reaches that semester.");
        }
        hint.setText(text.toString());
    }

    private String save() throws Exception {
        Intake chosen = chosenIntake();
        if (chosen == null) {
            throw new service.admin.ValidationException("Choose an intake.");
        }
        int[] partIds = new int[parts.size()];
        int[] teacherIds = new int[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            partIds[i] = parts.get(i).id();
            Teacher t = (Teacher) pickers.get(i).getSelectedItem();
            teacherIds[i] = t == null ? 0 : t.id();
        }
        result = context.portal().offerings().prepare(chosen.id(), course.id(),
                (Integer) semester.getSelectedItem(), "Compulsory".equals(type.getSelectedItem()),
                section.getText(), partIds, teacherIds);
        return course.code() + " is ready for " + result.sectionName()
                + ". Place its classes on the timetable.";
    }
}
