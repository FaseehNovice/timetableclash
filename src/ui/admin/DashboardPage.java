package ui.admin;

import datastructures.ArrayList;
import model.CourseOffering;
import model.DashboardStats;
import service.admin.PeriodFitService;
import ui.UIUtils;
import ui.components.CustomButton;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

// Live figures from the database (one table) and the offerings that still
// need work (two tables). Double-click a figure to open its screen, or an
// offering to open it under Offerings & Teachers.
public final class DashboardPage extends AdminPage {
    // label, screen to open, whether a non-zero count needs attention
    private record Figure(String label, String page, boolean attention, int count) {
    }

    private final RowTableModel<Figure> figureModel =
            new RowTableModel<Figure>("Figure", "Count") {
                @Override
                protected Object value(Figure row, int column) {
                    return column == 0 ? row.label() : (Object) row.count();
                }
            };
    private final JTable figures = AdminUI.table(figureModel);
    private final RowTableModel<CourseOffering> noTeacherModel = offeringModel();
    private final RowTableModel<CourseOffering> noClassesModel = offeringModel();
    private final JLabel noTeacherTitle = AdminUI.heading("Offerings without a teacher");
    private final JLabel noClassesTitle = AdminUI.heading("Offerings without timetable classes");
    private final CustomButton fit = CustomButton.secondary("Fit timetable to periods…");
    private PeriodFitService.Plan fitPlan;

    public DashboardPage(AdminContext context) {
        super(context, "Dashboard", "Current semester of each intake");
        CustomButton refresh = CustomButton.secondary("Refresh");
        refresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                refresh();
            }
        });
        fit.setToolTipText("Give every course part whole 90-minute periods and move every "
                + "class onto the periods (09:00, 10:30, 12:00, 13:30, 15:00)");
        fit.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                fitToPeriods();
            }
        });
        addAction(fit);
        addAction(refresh);

        AdminUI.widths(figures, 0, 70);
        figures.getColumnModel().getColumn(1).setCellRenderer(new CountRenderer());
        figures.setToolTipText("Double-click to open the screen");
        figures.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                Figure row = AdminUI.selected(figures, figureModel);
                if (event.getClickCount() == 2 && row != null) {
                    context.showPage(row.page(), null);
                }
            }
        });
        JPanel left = AdminUI.section("Figures", null, AdminUI.scroll(figures));
        left.setPreferredSize(new Dimension(330, 300));

        JPanel lists = AdminUI.transparent(new GridLayout(2, 1, 0, 14));
        lists.add(titled(noTeacherTitle, list(noTeacherModel,
                "Every active offering has a teacher for each part.")));
        lists.add(titled(noClassesTitle, list(noClassesModel,
                "Every active offering has classes in the timetable.")));

        JPanel body = AdminUI.transparent(new BorderLayout(18, 0));
        body.add(left, BorderLayout.WEST);
        body.add(lists, BorderLayout.CENTER);
        setBody(body);
    }

    @Override
    protected boolean enabledWhenIdle(JComponent component) {
        if (component == fit) {
            return fitPlan != null && !fitPlan.nothingToDo();
        }
        return true;
    }

    // Shows what fitting the timetable to the periods would change, and does
    // it (one transaction) when the administrator confirms.
    private void fitToPeriods() {
        run("Planning…", new Job<PeriodFitService.Plan>() {
            @Override
            public PeriodFitService.Plan call() throws Exception {
                return context.portal().periodFit().preview();
            }
        }, new Then<PeriodFitService.Plan>() {
            @Override
            public void accept(PeriodFitService.Plan plan) {
                if (plan.nothingToDo()) {
                    success("Every course part and class already follows the periods.");
                    refresh();
                    return;
                }
                StringBuilder details = new StringBuilder();
                if (!plan.clashes().isEmpty()) {
                    details.append("No free period found (placed with a clash, fix by hand):\n");
                    for (String line : plan.clashes()) {
                        details.append("  ").append(line).append('\n');
                    }
                    details.append('\n');
                }
                if (!plan.parts().isEmpty()) {
                    details.append("Course parts lengthened to whole periods:\n");
                    for (model.PartChange part : plan.parts()) {
                        details.append("  ").append(part).append('\n');
                    }
                    details.append('\n');
                }
                details.append("Classes moved:\n");
                for (String line : plan.moves()) {
                    details.append("  ").append(line).append('\n');
                }
                javax.swing.JTextArea list = new javax.swing.JTextArea(details.toString());
                list.setEditable(false);
                list.setFont(UIUtils.font(12, java.awt.Font.PLAIN));
                list.setForeground(UIUtils.TEXT);
                list.setBackground(UIUtils.SURFACE);
                list.setCaretPosition(0);
                JComponent scroll = AdminUI.scroll(list);
                scroll.setPreferredSize(new Dimension(760, 320));

                FormDialog form = new FormDialog(context, "Fit timetable to periods",
                        "Fit timetable");
                form.addWide(AdminDialogs.text("Classes run in whole periods of 1 h 30 min "
                        + "starting at 09:00, 10:30, 12:00, 13:30 and 15:00. This lengthens "
                        + plan.parts().size() + " course part(s) to whole periods and moves "
                        + plan.classesMoved() + " of " + plan.classes() + " classes to the "
                        + "nearest period where their section and teacher are free (the same "
                        + "day when possible). Combined classes move together; classes already "
                        + "on the periods stay. "
                        + (plan.clashes().isEmpty() ? "Every class finds a free period."
                        : plan.clashes().size() + " class(es) find no free period and are "
                        + "listed first.") + " Everything is saved in one step."));
                form.addWide(scroll);
                form.onSubmit(new FormDialog.Submit() {
                    @Override
                    public String run() throws Exception {
                        PeriodFitService.Plan done = context.portal().periodFit().apply();
                        return done.classesMoved() + " class(es) moved and " + done.parts().size()
                                + " course part(s) lengthened"
                                + (done.clashes().isEmpty() ? "." : "; " + done.clashes().size()
                                + " need a new time (see Timetable Slots).");
                    }
                });
                if (form.open()) {
                    success(form.resultMessage());
                    refresh();
                }
            }
        });
    }

    private static JComponent titled(JLabel title, JComponent content) {
        JPanel panel = AdminUI.transparent(new BorderLayout(0, 6));
        panel.add(title, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private JComponent list(RowTableModel<CourseOffering> model, String empty) {
        JTable table = AdminUI.table(model);
        AdminUI.widths(table, 70, 90, 0, 160);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    CourseOffering offering = AdminUI.selected(table, model);
                    if (offering != null) {
                        context.showPage("offerings", offering);
                    }
                }
            }
        });
        table.setToolTipText("Double-click to open the offering");
        AdminUI.emptyText(table, empty);
        return AdminUI.scroll(table);
    }

    private static RowTableModel<CourseOffering> offeringModel() {
        return new RowTableModel<CourseOffering>("Intake", "Code", "Course", "Section") {
            @Override
            protected Object value(CourseOffering row, int column) {
                return switch (column) {
                    case 0 -> row.intakeName();
                    case 1 -> row.courseCode();
                    case 2 -> row.courseTitle();
                    default -> row.sectionName();
                };
            }
        };
    }

    @Override
    public void refresh() {
        run("Loading dashboard…", new Job<Object[]>() {
            @Override
            public Object[] call() throws Exception {
                return new Object[] {
                        context.portal().dashboard().stats(),
                        context.portal().dashboard().withoutTeacher(),
                        context.portal().dashboard().withoutClasses(),
                        context.portal().periodFit().preview()};
            }
        }, new Then<Object[]>() {
            @Override
            public void accept(Object[] value) {
                DashboardStats s = (DashboardStats) value[0];
                ArrayList<Figure> rows = new ArrayList<>();
                rows.add(new Figure("Teachers", "teachers", false, s.teachers()));
                rows.add(new Figure("Courses", "courses", false, s.courses()));
                rows.add(new Figure("Programs", "programs", false, s.programs()));
                rows.add(new Figure("Intakes", "programs", false, s.intakes()));
                rows.add(new Figure("Active course offerings", "offerings", false,
                        s.activeOfferings()));
                rows.add(new Figure("Scheduled classes", "slots", false, s.scheduledClasses()));
                rows.add(new Figure("Offerings without a teacher", "offerings", true,
                        s.offeringsWithoutTeacher()));
                rows.add(new Figure("Offerings without classes", "slots", true,
                        s.offeringsWithoutSlots()));
                rows.add(new Figure("Curriculum courses not offered", "offerings", true,
                        s.curriculumCoursesNotOffered()));
                fitPlan = (PeriodFitService.Plan) value[3];
                rows.add(new Figure("Classes off the 90-minute periods", "slots", true,
                        fitPlan.classesMoved()));
                rows.add(new Figure("Course parts not in whole periods", "courses", true,
                        fitPlan.parts().size()));
                updateGuarded();
                figureModel.setRows(rows);
                ArrayList<CourseOffering> noTeacher = (ArrayList<CourseOffering>) value[1];
                ArrayList<CourseOffering> noClasses = (ArrayList<CourseOffering>) value[2];
                noTeacherModel.setRows(noTeacher);
                noClassesModel.setRows(noClasses);
                setSubtitle("Current semester of each intake  ·  updated "
                        + java.time.LocalTime.now().withNano(0));
            }
        });
    }

    // Counts right-aligned; amber when a figure that needs attention is not 0.
    private final class CountRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean selected, boolean focus,
                                                       int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            Figure figure = figureModel.row(table.convertRowIndexToModel(row));
            boolean attention = figure.attention() && figure.count() > 0;
            setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            setHorizontalAlignment(SwingConstants.RIGHT);
            setFont(UIUtils.font(12, attention ? Font.BOLD : Font.PLAIN));
            setForeground(attention ? UIUtils.WARNING : UIUtils.TEXT);
            setBackground(selected ? table.getSelectionBackground() : UIUtils.SURFACE);
            return this;
        }
    }
}
