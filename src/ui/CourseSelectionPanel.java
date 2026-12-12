package ui;

import model.AcademicScheme;
import model.Course;
import model.CourseCatalog;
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
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Left panel: pick session and intake year, then select courses. Each course
 * is a compact card; click it to select it, or drag its handle onto the timetable.
 */
public final class CourseSelectionPanel extends JPanel {
    private final JComboBox<String> seasonBox =
            new JComboBox<>(new String[]{"Fall", "Spring"});
    private final JComboBox<Integer> yearBox = new JComboBox<>();
    private final JTextField searchField = new PlaceholderField("Search courses…");
    private final JLabel schemeLabel = new JLabel(" ");
    private final JLabel statusLabel = new JLabel("No courses selected");
    private final CardListPanel cardList = new CardListPanel();
    private final Map<Long, CourseCard> cards = new LinkedHashMap<>();
    private final Set<Long> selected = new LinkedHashSet<>();
    private final List<AcademicScheme> schemes = new ArrayList<>();
    private CourseCatalog catalog;
    private Consumer<AcademicScheme> schemeListener;
    private Consumer<Set<Long>> selectionListener;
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

        schemeLabel.setFont(UIUtils.font(12, Font.PLAIN));
        schemeLabel.setForeground(UIUtils.MUTED);
        schemeLabel.setAlignmentX(LEFT_ALIGNMENT);
        top.add(schemeLabel);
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
        compulsory.addActionListener(event -> selectCompulsory());
        clear.addActionListener(event -> clearSelection());
        buttons.add(compulsory);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(clear);
        bottom.add(buttons, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);

        seasonBox.addActionListener(event -> schemeChanged());
        yearBox.addActionListener(event -> schemeChanged());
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

    public void setSchemeListener(Consumer<AcademicScheme> listener) {
        schemeListener = listener;
    }

    public void setSelectionListener(Consumer<Set<Long>> listener) {
        selectionListener = listener;
    }

    public void setSchemes(List<AcademicScheme> allSchemes) {
        schemes.clear();
        schemes.addAll(allSchemes);
        List<Integer> years = schemes.stream()
                .filter(scheme -> season(scheme) != null)
                .map(AcademicScheme::academicYear)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        updatingCombos = true;
        yearBox.setModel(new DefaultComboBoxModel<>(years.toArray(Integer[]::new)));
        updatingCombos = false;
        schemeChanged();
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

    public void setCatalog(CourseCatalog courseCatalog, Set<Long> initialSelection) {
        catalog = courseCatalog;
        selected.clear();
        selected.addAll(initialSelection);
        cards.clear();
        for (Course course : catalog.courses()) {
            cards.put(course.id(), new CourseCard(course,
                    catalog.primaryProfessor(course.id()), this::toggle));
        }
        IntakeSummary info = new IntakeSummary(catalog);
        schemeLabel.setText(info.text());
        rebuildCards();
    }

    /** Updates the selection without notifying the listener (undo, drops). */
    public void setSelectedSilently(Set<Long> ids) {
        selected.clear();
        selected.addAll(ids);
        cards.forEach((id, card) -> card.setSelected(selected.contains(id)));
        updateStatus();
    }

    public void setProfessors(Map<Long, String> professors) {
        professors.forEach((id, professor) -> {
            CourseCard card = cards.get(id);
            if (card != null) {
                card.setProfessor(professor);
            }
        });
    }

    private void schemeChanged() {
        if (updatingCombos) {
            return;
        }
        String season = (String) seasonBox.getSelectedItem();
        Integer year = (Integer) yearBox.getSelectedItem();
        AcademicScheme scheme = schemes.stream()
                .filter(candidate -> year != null && candidate.academicYear() == year
                        && season != null && season.equalsIgnoreCase(season(candidate)))
                .findFirst()
                .orElse(null);
        if (scheme == null) {
            schemeLabel.setText("No " + season + " " + year + " intake.");
            showLoading("There is no " + season + " intake for " + year
                    + ". Choose another session or year.");
            if (schemeListener != null) {
                schemeListener.accept(null);
            }
            return;
        }
        schemeLabel.setText("Loading " + scheme.admissionBatch() + "…");
        if (schemeListener != null) {
            schemeListener.accept(scheme);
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
        List<CourseCard> core = new ArrayList<>();
        List<CourseCard> electives = new ArrayList<>();
        java.util.TreeMap<Integer, List<CourseCard>> earlier = new java.util.TreeMap<>();
        for (CourseCard card : cards.values()) {
            Course course = card.course();
            card.setSelected(selected.contains(course.id()));
            if (!query.isEmpty() && !course.title().toLowerCase().contains(query)
                    && !course.code().toLowerCase().contains(query)) {
                continue;
            }
            if (course.earlierSemester() > 0) {
                earlier.computeIfAbsent(course.earlierSemester(), ignored -> new ArrayList<>())
                        .add(card);
            } else {
                (course.compulsory() ? core : electives).add(card);
            }
        }
        addGroup("CORE", core);
        addGroup("ELECTIVE", electives);
        earlier.forEach((semester, group) ->
                addGroup("EARLIER SEMESTER " + semester, group));
        if (core.isEmpty() && electives.isEmpty() && earlier.isEmpty()) {
            cardList.add(muted(cards.isEmpty()
                    ? "This intake has no course offerings."
                    : "No course matches your search."));
        }
        cardList.add(Box.createVerticalGlue());
        cardList.revalidate();
        cardList.repaint();
        updateStatus();
    }

    private void addGroup(String name, List<CourseCard> groupCards) {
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
        long id = card.course().id();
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
        catalog.courses().stream()
                .filter(Course::compulsory)
                .forEach(course -> selected.add(course.id()));
        cards.forEach((id, card) -> card.setSelected(selected.contains(id)));
        updateStatus();
        fireSelection();
    }

    private void clearSelection() {
        if (selected.isEmpty()) {
            return;
        }
        selected.clear();
        cards.values().forEach(card -> card.setSelected(false));
        updateStatus();
        fireSelection();
    }

    private void fireSelection() {
        if (selectionListener != null) {
            selectionListener.accept(new LinkedHashSet<>(selected));
        }
    }

    private void updateStatus() {
        if (catalog == null || selected.isEmpty()) {
            statusLabel.setText("No courses selected");
            statusLabel.setForeground(UIUtils.MUTED);
            return;
        }
        int credits = catalog.courses().stream()
                .filter(course -> selected.contains(course.id()))
                .mapToInt(Course::creditHours)
                .sum();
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
        JLabel label = new JLabel("<html>" + text + "</html>");
        label.setFont(UIUtils.font(12, Font.ITALIC));
        label.setForeground(UIUtils.MUTED);
        label.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private static String season(AcademicScheme scheme) {
        String batch = scheme.admissionBatch().toUpperCase();
        if (batch.startsWith("FA")) {
            return "Fall";
        }
        if (batch.startsWith("SP")) {
            return "Spring";
        }
        return null;
    }

    /** Summary line describing the loaded intake. */
    private record IntakeSummary(CourseCatalog catalog) {
        String text() {
            return catalog.scheme().admissionBatch() + "  ·  " + catalog.scheme().name()
                    + "  ·  Semester " + catalog.section().semesterNumber();
        }
    }

    /** Vertical card list that always matches the viewport width. */
    private static final class CardListPanel extends JPanel implements Scrollable {
        private CardListPanel() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle rect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle rect, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL ? rect.height : rect.width;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /** Text field that shows a hint while empty. */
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
