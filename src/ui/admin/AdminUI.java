package ui.admin;

import ui.Theme;
import ui.UIUtils;
import ui.components.PlaceholderField;
import ui.components.RoundedPanel;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.regex.Pattern;

// Building blocks for the portal's screens, styled like the optimizer:
// same fonts, colours, fields and combo boxes; flat panels on the window
// background, plain bordered tables like the optimizer's course list, and a
// rounded surface only around a timetable grid (as in the optimizer).
public final class AdminUI {
    private AdminUI() {
    }

    public static JLabel title(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UIUtils.font(22, Font.BOLD));
        label.setForeground(UIUtils.TEXT);
        return label;
    }

    // A panel title, like the optimizer's "Course List".
    public static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UIUtils.font(16, Font.BOLD));
        label.setForeground(UIUtils.TEXT);
        return label;
    }

    // A field label, like the optimizer's "Session" and "Intake year".
    // Written in sentence case even when given in capitals.
    public static JLabel caption(String text) {
        JLabel label = new JLabel(sentenceCase(text));
        label.setFont(UIUtils.font(11, Font.BOLD));
        label.setForeground(UIUtils.MUTED);
        return label;
    }

    static String sentenceCase(String text) {
        if (text == null || !text.equals(text.toUpperCase()) || text.isBlank()) {
            return text;
        }
        String lower = text.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    public static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UIUtils.font(12, Font.PLAIN));
        label.setForeground(UIUtils.MUTED);
        return label;
    }

    public static JPanel transparent(java.awt.LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    public static JPanel row(JComponent... components) {
        JPanel panel = transparent(new FlowLayout(FlowLayout.LEFT, 8, 0));
        for (JComponent component : components) {
            panel.add(component);
        }
        return panel;
    }

    public static JPanel rightRow(JComponent... components) {
        JPanel panel = transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        for (JComponent component : components) {
            panel.add(component);
        }
        return panel;
    }

    // A plain group on the window background. The padding argument is kept
    // for callers; groups sit flat like the optimizer's left panel.
    public static JPanel card(JComponent content, int padding) {
        JPanel panel = transparent(new BorderLayout());
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    // The rounded surface the optimizer draws around its timetable grid.
    public static RoundedPanel gridCard(JComponent grid) {
        RoundedPanel card = new RoundedPanel(new BorderLayout(), UIUtils.SURFACE, 14);
        card.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 8));
        card.add(grid, BorderLayout.CENTER);
        return card;
    }

    // A titled group (title on the left, actions on the right), flat like
    // the optimizer's "Course List".
    public static JPanel section(String heading, JComponent actions, JComponent content) {
        JPanel inner = transparent(new BorderLayout(0, 6));
        JPanel top = transparent(new BorderLayout(10, 0));
        top.add(heading(heading), BorderLayout.WEST);
        // One header height for every group, so side-by-side tables line up.
        top.setPreferredSize(new Dimension(10, 34));
        if (actions != null) {
            top.add(actions, BorderLayout.EAST);
        }
        inner.add(top, BorderLayout.NORTH);
        inner.add(content, BorderLayout.CENTER);
        return inner;
    }

    public static JTextField field(int columns) {
        JTextField field = new JTextField(columns);
        return field;
    }

    public static PlaceholderField search(String placeholder) {
        PlaceholderField field = new PlaceholderField(placeholder);
        field.setPreferredSize(new Dimension(240, 32));
        return field;
    }

    public static <T> JComboBox<T> combo() {
        JComboBox<T> combo = new JComboBox<>();
        Theme.styleCombo(combo);
        combo.setPreferredSize(new Dimension(200, 32));
        return combo;
    }

    public static JCheckBox checkBox(String text) {
        JCheckBox box = new JCheckBox(text);
        box.setOpaque(false);
        box.setForeground(UIUtils.TEXT);
        box.setFont(UIUtils.font(13, Font.PLAIN));
        box.setFocusPainted(false);
        box.setIcon(new CheckIcon(false));
        box.setSelectedIcon(new CheckIcon(true));
        box.setIconTextGap(8);
        return box;
    }

    // The text shown in an empty table, e.g. "No teachers yet".
    public static void emptyText(JTable table, String text) {
        table.putClientProperty(EMPTY_TEXT, text);
        table.repaint();
    }

    private static final String EMPTY_TEXT = "admin.emptyText";

    public static JTable table(TableModel model) {
        JTable table = new JTable(model) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Object text = getClientProperty(EMPTY_TEXT);
                if (getRowCount() == 0) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g.setFont(UIUtils.font(12, Font.ITALIC));
                    g.setColor(UIUtils.MUTED);
                    g.drawString(text == null ? "Nothing to show." : text.toString(), 12, 24);
                    g.dispose();
                }
            }
        };
        // Same metrics and colours as the optimizer's course list table.
        table.setFillsViewportHeight(true);
        table.setRowHeight(26);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(UIUtils.BACKGROUND);
        table.setBackground(UIUtils.SURFACE);
        table.setForeground(UIUtils.TEXT);
        table.setSelectionBackground(UIUtils.blend(UIUtils.PRIMARY, UIUtils.SURFACE, 0.35));
        table.setSelectionForeground(UIUtils.TEXT);
        table.setFont(UIUtils.font(12, Font.PLAIN));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setAutoCreateRowSorter(false);
        table.setDefaultRenderer(Object.class, new CellRenderer());
        table.setDefaultRenderer(Integer.class, new CellRenderer());
        table.setDefaultRenderer(String.class, new CellRenderer());
        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(10, 27));
        header.setDefaultRenderer(new HeaderRenderer());
        header.setBackground(UIUtils.BACKGROUND);
        return table;
    }

    public static JScrollPane scroll(JComponent component) {
        JScrollPane scroll = new JScrollPane(component);
        Theme.styleScrollPane(scroll);
        scroll.getViewport().setOpaque(true);
        scroll.getViewport().setBackground(UIUtils.SURFACE);
        if (component instanceof JTable table) {
            scroll.setColumnHeaderView(table.getTableHeader());
            scroll.getColumnHeader().setBackground(UIUtils.SURFACE);
            scroll.setBorder(BorderFactory.createLineBorder(UIUtils.SURFACE_LIGHT));
        }
        return scroll;
    }

    public static void widths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            if (widths[i] > 0) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
                if (widths[i] < 90) {
                    table.getColumnModel().getColumn(i).setMaxWidth(widths[i] + 40);
                }
            }
        }
    }

    // Filters the table's rows by the field's text (any column, any case).
    public static <M extends TableModel> TableRowSorter<M> searchable(JTable table, M model,
                                                                     JTextField field) {
        TableRowSorter<M> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                apply();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                apply();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                apply();
            }

            private void apply() {
                String text = field.getText().trim();
                sorter.setRowFilter(text.isEmpty() ? null
                        : RowFilter.regexFilter("(?i)" + Pattern.quote(text)));
            }
        });
        return sorter;
    }

    public static <T> T selected(JTable table, RowTableModel<T> model) {
        int view = table.getSelectedRow();
        return view < 0 ? null : model.row(table.convertRowIndexToModel(view));
    }

    // A table cell whose text colour carries meaning (status, theory/lab),
    // as the optimizer colours its Status column.
    public static final class Pill {
        private final String text;
        private final Color color;

        public Pill(String text, Color color) {
            this.text = text;
            this.color = color;
        }

        public String text() {
            return text;
        }

        public Color color() {
            return color;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    // Readable text colour for a status colour on the dark table rows.
    static Color readable(Color color) {
        return UIUtils.blend(Color.WHITE, color, 0.35);
    }

    private static class CellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean selected, boolean focus,
                                                       int row, int column) {
            Pill pill = value instanceof Pill p ? p : null;
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
            setFont(UIUtils.font(12, Font.PLAIN));
            setForeground(pill == null ? UIUtils.TEXT : readable(pill.color()));
            setBackground(selected ? table.getSelectionBackground() : UIUtils.SURFACE);
            setHorizontalAlignment(value instanceof Integer ? SwingConstants.RIGHT
                    : SwingConstants.LEFT);
            setToolTipText(value == null ? null : String.valueOf(value));
            return this;
        }
    }

    private static final class HeaderRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean selected, boolean focus,
                                                       int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            setFont(UIUtils.font(11, Font.BOLD));
            setForeground(UIUtils.MUTED);
            setBackground(UIUtils.BACKGROUND);
            setOpaque(true);
            setText(value == null ? "" : value.toString());
            setHorizontalAlignment(table.getRowCount() > 0
                    && table.getValueAt(0, column) instanceof Integer
                    ? SwingConstants.RIGHT : SwingConstants.LEFT);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, UIUtils.BORDER),
                    BorderFactory.createEmptyBorder(5, 6, 5, 6)));
            return this;
        }
    }

    private static final class CheckIcon implements Icon {
        private final boolean checked;

        private CheckIcon(boolean checked) {
            this.checked = checked;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(checked ? UIUtils.PRIMARY : UIUtils.SURFACE);
            g.fillRoundRect(x, y, 16, 16, 5, 5);
            g.setColor(checked ? UIUtils.PRIMARY : UIUtils.BORDER);
            g.drawRoundRect(x, y, 15, 15, 5, 5);
            if (checked) {
                g.setColor(UIUtils.TEXT);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(x + 4, y + 8, x + 7, y + 11);
                g.drawLine(x + 7, y + 11, x + 12, y + 5);
            }
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }
}
