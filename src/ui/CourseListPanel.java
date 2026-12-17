package ui;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.Course;
import model.CourseCatalog;
import model.TeachingDay;
import model.Timetable;
import model.TimetableItem;
import model.TimetableSlot;
import ui.components.PayloadTransferHandler;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.TransferHandler;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumnModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

public final class CourseListPanel extends JPanel {
    private static final String[] COLUMNS = {
            "", "Course", "CH", "Type", "Day", "Time", "Teacher", "Status"
    };
    private static final double[] WIDTHS = {0.04, 0.27, 0.04, 0.08, 0.10, 0.13, 0.22, 0.12};
    private static final int DELETE_COLUMN = 0;
    private static final int COURSE_COLUMN = 1;
    private static final int CH_COLUMN = 2;
    private static final String STATUS_SELECTED = "Selected";
    private static final String STATUS_OPTION = "Other Option";

    private enum Kind { HEADER, PLACED, UNPLACED, OPTION, INFO }

    private record Row(Kind kind, int courseId, String[] cells, boolean clash) {
    }

    private final ArrayList<Row> rows = new ArrayList<>();
    private final RowModel model = new RowModel();
    private final JTable table = new ListTable();
    private final JLabel subtitle = new JLabel();
    private final TrashIcon trashIcon = new TrashIcon(false);
    private final TrashIcon trashIconHover = new TrashIcon(true);
    private IntConsumer removeListener;
    private int hoverDeleteRow = -1;

    public CourseListPanel() {
        super(new BorderLayout(0, 6));
        setOpaque(false);

        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        JLabel title = new JLabel("Course List");
        title.setFont(UIUtils.font(16, Font.BOLD));
        title.setForeground(UIUtils.TEXT);
        subtitle.setFont(UIUtils.font(12, Font.PLAIN));
        subtitle.setForeground(UIUtils.MUTED);
        subtitle.setText("Drag any row onto a highlighted timetable slot to swap it in.");
        header.add(title, BorderLayout.WEST);
        header.add(subtitle, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        table.setModel(model);
        table.setRowHeight(26);
        table.setFont(UIUtils.font(12, Font.PLAIN));
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(UIUtils.BACKGROUND);
        table.setFillsViewportHeight(true);
        table.setBackground(UIUtils.SURFACE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setDragEnabled(true);
        table.setTransferHandler(new PayloadTransferHandler(new Supplier<String>() {
            @Override
            public String get() {
                return selectedPayload();
            }
        }, TransferHandler.COPY, null));
        table.setDefaultRenderer(Object.class, new RowRenderer());
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setResizingAllowed(false);
        table.getTableHeader().setDefaultRenderer(new HeaderRenderer());

        MouseAdapter deleteMouse = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = deletableRowAt(event.getPoint());
                if (row >= 0 && removeListener != null) {
                    removeListener.accept(rows.get(row).courseId());
                }
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                setHoverDeleteRow(deletableRowAt(event.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent event) {
                setHoverDeleteRow(-1);
            }
        };
        table.addMouseListener(deleteMouse);
        table.addMouseMotionListener(deleteMouse);

        JScrollPane scrollPane = new JScrollPane(table);
        Theme.styleScrollPane(scrollPane);
        scrollPane.getViewport().setBackground(UIUtils.SURFACE);
        scrollPane.getViewport().setOpaque(true);
        scrollPane.setBorder(BorderFactory.createLineBorder(UIUtils.SURFACE_LIGHT));
        add(scrollPane, BorderLayout.CENTER);
    }

    @Override
    public void doLayout() {
        super.doLayout();
        TableColumnModel columns = table.getColumnModel();
        int width = table.getParent() == null ? getWidth() : table.getParent().getWidth();
        for (int i = 0; i < WIDTHS.length && i < columns.getColumnCount(); i++) {
            columns.getColumn(i).setPreferredWidth((int) (width * WIDTHS[i]));
        }
    }

    public void setRemoveListener(IntConsumer listener) {
        removeListener = listener;
    }

    private int deletableRowAt(Point point) {
        int row = table.rowAtPoint(point);
        int column = table.columnAtPoint(point);
        if (row < 0 || row >= rows.size() || column != DELETE_COLUMN) {
            return -1;
        }
        Kind kind = rows.get(row).kind();
        return kind == Kind.PLACED || kind == Kind.UNPLACED ? row : -1;
    }

    private void setHoverDeleteRow(int row) {
        if (row == hoverDeleteRow) {
            return;
        }
        int previous = hoverDeleteRow;
        hoverDeleteRow = row;
        table.setCursor(row >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                : Cursor.getDefaultCursor());
        if (previous >= 0 && previous < rows.size()) {
            table.repaint(table.getCellRect(previous, DELETE_COLUMN, true));
        }
        if (row >= 0) {
            table.repaint(table.getCellRect(row, DELETE_COLUMN, true));
        }
    }

    public void setData(CourseCatalog catalog, Timetable timetable, HashSet<Integer> selected,
                        HashMap<TimetableItem, ArrayList<TimetableItem>> clashes,
                        ArrayList<TimetableSlot> options) {
        rows.clear();
        if (catalog != null) {
            ArrayList<Course> selectedCourses = new ArrayList<>();
            for (Course course : catalog.courses()) {
                if (selected.contains(course.id())) {
                    selectedCourses.add(course);
                }
            }
            ArrayList<TimetableItem> items = timetable.items();
            rows.add(new Row(Kind.HEADER, 0, cells("SELECTED COURSES  ·  "
                    + selectedCourses.size() + " course(s), "
                    + items.size() + " class(es)"
                    + (clashes.isEmpty() ? "" : "  ·  " + clashes.size()
                    + " class(es) clashing")), false));
            if (selectedCourses.isEmpty()) {
                rows.add(new Row(Kind.INFO, 0,
                        cells("No courses selected yet. Click a course card or drag it onto the timetable."),
                        false));
            }
            for (Course course : selectedCourses) {
                ArrayList<TimetableItem> courseItems = new ArrayList<>();
                for (TimetableItem item : items) {
                    if (item.courseId() == course.id()) {
                        courseItems.add(item);
                    }
                }
                courseItems.sort(new Comparator<TimetableItem>() {
                    @Override
                    public int compare(TimetableItem a, TimetableItem b) {
                        int result = b.slot().sessionType().compareTo(a.slot().sessionType());
                        if (result == 0) {
                            result = Integer.compare(TeachingDay.indexOf(a.slot().dayOfWeek()),
                                    TeachingDay.indexOf(b.slot().dayOfWeek()));
                        }
                        if (result == 0) {
                            result = a.slot().startTime().compareTo(b.slot().startTime());
                        }
                        return result;
                    }
                });
                if (courseItems.isEmpty()) {
                    rows.add(new Row(Kind.UNPLACED, course.id(), new String[]{
                            "", course.title(), String.valueOf(course.creditHours()),
                            "-", "-", "-", catalog.primaryTeacher(course.id()),
                            STATUS_SELECTED}, false));
                    continue;
                }
                for (TimetableItem item : courseItems) {
                    TimetableSlot slot = item.slot();
                    ArrayList<TimetableItem> clashWith = clashes.get(item);
                    boolean clash = clashWith != null && !clashWith.isEmpty();
                    rows.add(new Row(Kind.PLACED, course.id(), new String[]{
                            "", course.title(), String.valueOf(course.creditHours()),
                            UIUtils.sessionLabel(slot.sessionType()),
                            UIUtils.titleCase(slot.dayOfWeek()),
                            UIUtils.timeRange(slot.startTime(), slot.endTime()),
                            slot.teacherName(), STATUS_SELECTED}, clash));
                }
            }

            rows.add(new Row(Kind.HEADER, 0, cells("AVAILABLE OPTIONS  ·  "
                    + options.size() + " clash-free class(es) in other sections, not chosen"
                    + " because the optimizer preferred earlier, more compact (left-aligned) slots"), false));
            if (options.isEmpty()) {
                rows.add(new Row(Kind.INFO, 0,
                        cells("No other section fits the selected courses without a clash."),
                        false));
            }
            for (TimetableSlot slot : options) {
                Course course = catalog.course(slot.courseId());
                rows.add(new Row(Kind.OPTION, slot.courseId(), new String[]{
                        "", course == null ? slot.courseTitle() : course.title(),
                        course == null ? "-" : String.valueOf(course.creditHours()),
                        UIUtils.sessionLabel(slot.sessionType()),
                        UIUtils.titleCase(slot.dayOfWeek()),
                        UIUtils.timeRange(slot.startTime(), slot.endTime()),
                        slot.teacherName(), STATUS_OPTION}, false));
            }
        }
        model.fireTableDataChanged();
    }

    private static String[] cells(String first) {
        String[] cells = new String[COLUMNS.length];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = "";
        }
        cells[0] = first;
        return cells;
    }

    private String selectedPayload() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= rows.size()) {
            return null;
        }
        Row selected = rows.get(row);
        if (selected.kind() == Kind.HEADER || selected.kind() == Kind.INFO) {
            return null;
        }
        return DragPayload.course(selected.courseId()).encode();
    }

    private final class RowModel extends AbstractTableModel {
        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            Row value = rows.get(row);
            return value.kind() == Kind.HEADER || value.kind() == Kind.INFO
                    ? "" : value.cells()[column];
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    private final class ListTable extends JTable {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Rectangle clip = g.getClipBounds();
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                if (row.kind() != Kind.HEADER && row.kind() != Kind.INFO) {
                    continue;
                }
                Rectangle rect = getCellRect(i, 0, true)
                        .union(getCellRect(i, getColumnCount() - 1, true));
                if (clip != null && !clip.intersects(rect)) {
                    continue;
                }
                boolean header = row.kind() == Kind.HEADER;
                g.setColor(header ? UIUtils.BACKGROUND : UIUtils.SURFACE);
                g.fillRect(rect.x, rect.y, rect.width, rect.height);
                g.setFont(header ? UIUtils.font(11, Font.BOLD) : UIUtils.font(12, Font.ITALIC));
                g.setColor(header ? UIUtils.ACCENT : UIUtils.MUTED);
                FontMetrics metrics = g.getFontMetrics();
                g.drawString(UIUtils.ellipsize(row.cells()[0], metrics, rect.width - 20),
                        rect.x + 10,
                        rect.y + (rect.height - metrics.getHeight()) / 2 + metrics.getAscent());
            }
            g.dispose();
        }
    }

    private final class RowRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable source, Object value,
                                                       boolean selected, boolean focus,
                                                       int rowIndex, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    source, value, selected, false, rowIndex, column);
            label.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            label.setIcon(null);
            Row row = rows.get(rowIndex);
            Color background = UIUtils.SURFACE;
            Color foreground = UIUtils.TEXT;
            Font font = UIUtils.font(12, column == COURSE_COLUMN ? Font.BOLD : Font.PLAIN);
            switch (row.kind()) {
                case PLACED -> {
                    if (row.clash()) {
                        background = UIUtils.CLASH_ROW;
                        if (column == COLUMNS.length - 1) {
                            foreground = new Color(254, 202, 202);
                            font = UIUtils.font(12, Font.BOLD);
                        }
                    } else if (column == COLUMNS.length - 1) {
                        foreground = UIUtils.SUCCESS;
                    }
                }
                case UNPLACED -> {
                    if (column == COLUMNS.length - 1) {
                        foreground = UIUtils.WARNING;
                    }
                }
                case OPTION -> {
                    background = UIUtils.blend(UIUtils.BACKGROUND, UIUtils.SURFACE, 0.35);
                    foreground = column == COLUMNS.length - 1
                            ? UIUtils.ACCENT : new Color(203, 213, 225);
                    if (column == COURSE_COLUMN) {
                        font = UIUtils.font(12, Font.PLAIN);
                    }
                }
                default -> {
                }
            }
            if (selected && row.kind() != Kind.HEADER && row.kind() != Kind.INFO) {
                background = UIUtils.blend(UIUtils.PRIMARY, background, 0.35);
            }
            label.setBackground(background);
            label.setForeground(foreground);
            label.setFont(font);
            boolean centered = column == CH_COLUMN || column == DELETE_COLUMN;
            label.setHorizontalAlignment(centered ? SwingConstants.CENTER : SwingConstants.LEFT);
            label.setToolTipText(value == null || value.toString().isEmpty()
                    ? null : value.toString());
            if (column == DELETE_COLUMN
                    && (row.kind() == Kind.PLACED || row.kind() == Kind.UNPLACED)) {
                label.setText("");
                label.setIcon(rowIndex == hoverDeleteRow ? trashIconHover : trashIcon);
                label.setToolTipText("Remove this course from the timetable");
            }
            return label;
        }
    }

    private static final class HeaderRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable source, Object value,
                                                       boolean selected, boolean focus,
                                                       int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    source, value, false, false, row, column);
            label.setOpaque(true);
            label.setBackground(UIUtils.BACKGROUND);
            label.setForeground(UIUtils.MUTED);
            label.setFont(UIUtils.font(11, Font.BOLD));
            label.setHorizontalAlignment(column == CH_COLUMN || column == DELETE_COLUMN
                    ? SwingConstants.CENTER : SwingConstants.LEFT);
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, UIUtils.BORDER),
                    BorderFactory.createEmptyBorder(5, 6, 5, 6)));
            return label;
        }
    }

    private static final class TrashIcon implements Icon {
        private static final int SIZE = 14;
        private final boolean hover;

        private TrashIcon(boolean hover) {
            this.hover = hover;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(hover ? new Color(248, 113, 113) : UIUtils.MUTED);
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.translate(x, y);
            g.drawLine(1, 3, 13, 3);
            g.drawLine(5, 3, 5, 1);
            g.drawLine(5, 1, 9, 1);
            g.drawLine(9, 1, 9, 3);
            g.drawRoundRect(3, 3, 8, 10, 2, 2);
            g.drawLine(6, 6, 6, 10);
            g.drawLine(8, 6, 8, 10);
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }
}
