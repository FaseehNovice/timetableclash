package ui;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.Course;
import model.CourseCatalog;
import model.Intake;
import ui.components.CourseCard;
import ui.components.CustomButton;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Comparator;
import java.util.function.Consumer;

public final class CourseSelectionPanel extends JPanel {
    private final JComboBox<String> seasonBox =
            new JComboBox<>(new String[]{"Fall", "Spring"});
    private final JComboBox<Integer> yearBox = new JComboBox<>();
    private final JTextField searchField = new PlaceholderField("Search courses…");
    private final JLabel intakeLabel = new JLabel(" ");
    private final JLabel statusLabel = new JLabel("No courses selected");
    private final CardListPanel cardList = new CardListPanel();
    private final HashMap<Integer, CourseCard> cards = new HashMap<>();
    private final HashSet<Integer> selected = new HashSet<>();
    private final ArrayList<Intake> intakes = new ArrayList<>();
    private CourseCatalog catalog;
    private Consumer<Intake> intakeListener;
    private Consumer<HashSet<Integer>> selectionListener;
    private boolean updatingCombos;

    public CourseSelectionPanel() {
        super(new BorderLayout(0, 12));
        setOpaque(true);
        setBackground(UIUtils.BACKGROUND);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, UIUtils.SURFACE_LIGHT),
                BorderFactory.createEmptyBorder(18, 18, 16, 16)));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Select Courses");
        title.setFont(UIUtils.font(22, Font.BOLD));
        title.setForeground(UIUtils.TEXT);
        title.setAlignmentX(LEFT_ALIGNMENT);
        top.add(title);
        top.add(Box.createVerticalStrut(12));

        JPanel combos = new JPanel(new GridLayout(2, 2, 10, 4));
        combos.setOpaque(false);
        combos.add(caption("Session"));
        combos.add(caption("Intake year"));
        Theme.styleCombo(seasonBox);
        Theme.styleCombo(yearBox);
        combos.add(seasonBox);
        combos.add(yearBox);
        combos.setAlignmentX(LEFT_ALIGNMENT);
        combos.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        top.add(combos);
        top.add(Box.createVerticalStrut(8));

        intakeLabel.setFont(UIUtils.font(12, Font.PLAIN));
        intakeLabel.setForeground(UIUtils.MUTED);
        intakeLabel.setAlignmentX(LEFT_ALIGNMENT);
        top.add(intakeLabel);
        top.add(Box.createVerticalStrut(10));

        searchField.setAlignmentX(LEFT_ALIGNMENT);
        searchField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        top.add(searchField);
        top.add(Box.createVerticalStrut(6));
        JLabel hint = new JLabel("Click to select · drag the handle onto the timetable");
        hint.setFont(UIUtils.font(11, Font.PLAIN));
        hint.setForeground(UIUtils.MUTED);
        hint.setAlignmentX(LEFT_ALIGNMENT);
        top.add(hint);
        add(top, BorderLayout.NORTH);

        JScrollPane scrollPane = new JScrollPane(cardList);
        Theme.styleScrollPane(scrollPane);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(scrollPane, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.setOpaque(false);
        statusLabel.setFont(UIUtils.font(12, Font.BOLD));
        statusLabel.setForeground(UIUtils.MUTED);
        bottom.add(statusLabel, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.setOpaque(false);
        CustomButton compulsory = new CustomButton("Select all core");
        CustomButton clear = CustomButton.secondary("Clear");
        compulsory.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                selectCompulsory();
            }
        });
        clear.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                clearSelection();
            }
        });
        buttons.add(compulsory);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(clear);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        ActionListener changeIntake = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                intakeChanged();
            }
        };
        seasonBox.addActionListener(changeIntake);
        yearBox.addActionListener(changeIntake);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                rebuildCards();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                rebuildCards();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                rebuildCards();
            }
        });
    }

    public void setIntakeListener(Consumer<Intake> listener) {
        intakeListener = listener;
    }

    public void setSelectionListener(Consumer<HashSet<Integer>> listener) {
        selectionListener = listener;
    }

    public void setIntakes(ArrayList<Intake> allIntakes) {
        intakes.clear();
        intakes.addAll(allIntakes);
        HashSet<Integer> yearSet = new HashSet<>();
        for (Intake intake : intakes) {
            if (intake.season() != null) {
                yearSet.add(intake.year());
            }
        }
        ArrayList<Integer> years = yearSet.values();
        years.sort(Comparator.reverseOrder());
        updatingCombos = true;
        yearBox.setModel(new DefaultComboBoxModel<>(years.toArray(new Integer[years.size()])));
        updatingCombos = false;
        intakeChanged();
    }

    public void showLoading(String message) {
        catalog = null;
        cards.clear();
        selected.clear();
        cardList.removeAll();
        cardList.add(muted(message));
        cardList.revalidate();
        cardList.repaint();
        updateStatus();
    }

    public void setCatalog(CourseCatalog courseCatalog, HashSet<Integer> initialSelection) {
        catalog = courseCatalog;
        selected.clear();
        for (int id : initialSelection) {
            selected.add(id);
        }
        cards.clear();
        Consumer<CourseCard> onToggle = new Consumer<CourseCard>() {
            @Override
            public void accept(CourseCard card) {
                toggle(card);
            }
        };
        for (Course course : catalog.courses()) {
            cards.put(course.id(), new CourseCard(course,
                    catalog.primaryTeacher(course.id()), onToggle));
        }
        Intake intake = catalog.intake();
        intakeLabel.setText(intake.name() + "  ·  " + intake.programName()
                + "  ·  Semester " + intake.currentSemester());
        rebuildCards();
    }

    public void setSelectedSilently(HashSet<Integer> ids) {
        selected.clear();
        for (int id : ids) {
            selected.add(id);
        }
        refreshCardSelection();
        updateStatus();
    }

    public void setTeachers(HashMap<Integer, String> teachers) {
        for (int id : teachers.keys()) {
            CourseCard card = cards.get(id);
            if (card != null) {
                card.setTeacher(teachers.get(id));
            }
        }
    }

    private void refreshCardSelection() {
        for (CourseCard card : cards.values()) {
            card.setSelected(selected.contains(card.course().id()));
        }
    }

    private void intakeChanged() {
        if (updatingCombos) {
            return;
        }
        String season = (String) seasonBox.getSelectedItem();
        Integer year = (Integer) yearBox.getSelectedItem();
        Intake intake = null;
        for (Intake candidate : intakes) {
            if (year != null && candidate.year() == year
                    && season != null && season.equalsIgnoreCase(candidate.season())) {
                intake = candidate;
                break;
            }
        }
        if (intake == null) {
            intakeLabel.setText("No " + season + " " + year + " intake.");
            showLoading("There is no " + season + " intake for " + year
                    + ". Choose another session or year.");
            if (intakeListener != null) {
                intakeListener.accept(null);
            }
            return;
        }
        intakeLabel.setText("Loading " + intake.name() + "…");
        if (intakeListener != null) {
            intakeListener.accept(intake);
        }
    }

    private void rebuildCards() {
        cardList.removeAll();
        if (catalog == null) {
            cardList.revalidate();
            cardList.repaint();
            return;
        }
        String query = searchField.getText().trim().toLowerCase();
        ArrayList<CourseCard> core = new ArrayList<>();
        ArrayList<CourseCard> electives = new ArrayList<>();
        HashMap<Integer, ArrayList<CourseCard>> earlier = new HashMap<>();
        for (CourseCard card : cards.values()) {
            Course course = card.course();
            card.setSelected(selected.contains(course.id()));
            if (!query.isEmpty() && !course.title().toLowerCase().contains(query)
                    && !course.code().toLowerCase().contains(query)) {
                continue;
            }
            if (course.fromEarlierSemester()) {
                ArrayList<CourseCard> group = earlier.get(course.earlierSemester());
                if (group == null) {
                    group = new ArrayList<>();
                    earlier.put(course.earlierSemester(), group);
                }
                group.add(card);
            } else if (course.compulsory()) {
                core.add(card);
            } else {
                electives.add(card);
            }
        }
        addGroup("CORE", core);
        addGroup("ELECTIVE", electives);
        ArrayList<Integer> semesters = earlier.keys();
        semesters.sort(Comparator.naturalOrder());
        for (int semester : semesters) {
            addGroup("EARLIER SEMESTER " + semester, earlier.get(semester));
        }
        if (core.isEmpty() && electives.isEmpty() && earlier.isEmpty()) {
            cardList.add(muted(cards.isEmpty()
                    ? "This intake has no classes in the timetable."
                    : "No course matches your search."));
        }
        cardList.add(Box.createVerticalGlue());
        cardList.revalidate();
        cardList.repaint();
        updateStatus();
    }

    private void addGroup(String name, ArrayList<CourseCard> groupCards) {
        if (groupCards.isEmpty()) {
            return;
        }
        JLabel label = new JLabel(name);
        label.setFont(UIUtils.font(11, Font.BOLD));
        label.setForeground(UIUtils.ACCENT);
        label.setBorder(BorderFactory.createEmptyBorder(cardList.getComponentCount() == 0
                ? 2 : 12, 2, 6, 0));
        label.setAlignmentX(LEFT_ALIGNMENT);
        cardList.add(label);
        for (CourseCard card : groupCards) {
            card.setAlignmentX(LEFT_ALIGNMENT);
            cardList.add(card);
            cardList.add(Box.createVerticalStrut(5));
        }
    }

    private void toggle(CourseCard card) {
        int id = card.course().id();
        if (!selected.remove(id)) {
            selected.add(id);
        }
        card.setSelected(selected.contains(id));
        updateStatus();
        fireSelection();
    }

    private void selectCompulsory() {
        if (catalog == null) {
            return;
        }
        for (Course course : catalog.courses()) {
            if (course.compulsory()) {
                selected.add(course.id());
            }
        }
        refreshCardSelection();
        updateStatus();
        fireSelection();
    }

    private void clearSelection() {
        if (selected.isEmpty()) {
            return;
        }
        selected.clear();
        refreshCardSelection();
        updateStatus();
        fireSelection();
    }

    private void fireSelection() {
        if (selectionListener != null) {
            selectionListener.accept(new HashSet<>(selected));
        }
    }

    private void updateStatus() {
        if (catalog == null || selected.isEmpty()) {
            statusLabel.setText("No courses selected");
            statusLabel.setForeground(UIUtils.MUTED);
            return;
        }
        int credits = 0;
        for (Course course : catalog.courses()) {
            if (selected.contains(course.id())) {
                credits += course.creditHours();
            }
        }
        statusLabel.setText(selected.size() + " course(s) selected  ·  "
                + credits + " credit hours");
        statusLabel.setForeground(UIUtils.SUCCESS);
    }

    private static JLabel caption(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UIUtils.font(11, Font.BOLD));
        label.setForeground(UIUtils.MUTED);
        return label;
    }

    private static JComponent muted(String text) {
        JLabel label = new JLabel("<html><body style='width:240px'>" + text + "</body></html>");
        label.setFont(UIUtils.font(12, Font.ITALIC));
        label.setForeground(UIUtils.MUTED);
        label.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private static final class CardListPanel extends JPanel {
        private CardListPanel() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
        }
    }

    private static final class PlaceholderField extends JTextField {
        private final String placeholder;

        private PlaceholderField(String placeholder) {
            this.placeholder = placeholder;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getText().isEmpty()) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setColor(UIUtils.MUTED);
                g.setFont(getFont().deriveFont(Font.ITALIC));
                int y = (getHeight() - g.getFontMetrics().getHeight()) / 2
                        + g.getFontMetrics().getAscent();
                g.drawString(placeholder, getInsets().left, y);
                g.dispose();
            }
        }
    }
}
