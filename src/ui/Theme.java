package ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.basic.BasicComboBoxRenderer;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.plaf.metal.MetalLookAndFeel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

public final class Theme {
    private Theme() {
    }

    public static void apply() {
        UIManager.put("swing.boldMetal", Boolean.FALSE);
        try {
            UIManager.setLookAndFeel(new MetalLookAndFeel());
        } catch (Exception ignored) {
        }
        Border fieldBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UIUtils.BORDER, 1, true),
                BorderFactory.createEmptyBorder(6, 8, 6, 8));
        put("Panel.background", UIUtils.BACKGROUND);
        put("Label.foreground", UIUtils.TEXT);
        UIManager.put("Label.font", UIUtils.font(13, Font.PLAIN));
        put("TextField.background", UIUtils.SURFACE);
        put("TextField.foreground", UIUtils.TEXT);
        put("TextField.caretForeground", UIUtils.TEXT);
        put("TextField.selectionBackground", UIUtils.PRIMARY);
        put("TextField.selectionForeground", UIUtils.TEXT);
        put("TextField.inactiveForeground", UIUtils.MUTED);
        UIManager.put("TextField.border", fieldBorder);
        UIManager.put("TextField.font", UIUtils.font(13, Font.PLAIN));
        put("ComboBox.background", UIUtils.SURFACE);
        put("ComboBox.foreground", UIUtils.TEXT);
        put("ComboBox.selectionBackground", UIUtils.PRIMARY);
        put("ComboBox.selectionForeground", UIUtils.TEXT);
        UIManager.put("ComboBox.font", UIUtils.font(13, Font.PLAIN));
        put("List.background", UIUtils.SURFACE);
        put("List.foreground", UIUtils.TEXT);
        put("List.selectionBackground", UIUtils.PRIMARY);
        put("List.selectionForeground", UIUtils.TEXT);
        UIManager.put("PopupMenu.border",
                BorderFactory.createLineBorder(UIUtils.BORDER));
        put("Table.background", UIUtils.SURFACE);
        put("Table.foreground", UIUtils.TEXT);
        put("Table.gridColor", UIUtils.SURFACE_LIGHT);
        put("Table.selectionBackground", UIUtils.SURFACE_LIGHT);
        put("Table.selectionForeground", UIUtils.TEXT);
        put("TableHeader.background", UIUtils.BACKGROUND);
        put("TableHeader.foreground", UIUtils.MUTED);
        put("ScrollPane.background", UIUtils.BACKGROUND);
        put("Viewport.background", UIUtils.BACKGROUND);
        put("ScrollBar.background", UIUtils.BACKGROUND);
        put("ScrollBar.track", UIUtils.BACKGROUND);
        put("ScrollBar.trackHighlight", UIUtils.SURFACE);
        put("ScrollBar.thumb", UIUtils.BORDER);
        put("ScrollBar.thumbShadow", UIUtils.SURFACE_LIGHT);
        put("ScrollBar.thumbHighlight", UIUtils.MUTED);
        put("ScrollBar.shadow", UIUtils.SURFACE_LIGHT);
        put("ScrollBar.highlight", UIUtils.SURFACE);
        put("ScrollBar.darkShadow", UIUtils.BACKGROUND);
        UIManager.getLookAndFeelDefaults().put("ScrollBar.gradient", null);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        put("ToolTip.background", UIUtils.SURFACE_LIGHT);
        put("ToolTip.foreground", UIUtils.TEXT);
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(UIUtils.BORDER));
        put("OptionPane.background", UIUtils.BACKGROUND);
        put("OptionPane.messageForeground", UIUtils.TEXT);
        put("PasswordField.background", UIUtils.SURFACE);
        put("PasswordField.foreground", UIUtils.TEXT);
        put("PasswordField.caretForeground", UIUtils.TEXT);
        put("PasswordField.selectionBackground", UIUtils.PRIMARY);
        put("PasswordField.selectionForeground", UIUtils.TEXT);
        UIManager.put("PasswordField.border", fieldBorder);
        UIManager.put("PasswordField.font", UIUtils.font(13, Font.PLAIN));
        put("TextField.disabledBackground", UIUtils.BACKGROUND);
        put("TextArea.background", UIUtils.SURFACE);
        put("TextArea.foreground", UIUtils.TEXT);
        UIManager.put("TextArea.font", UIUtils.font(13, Font.PLAIN));
        put("CheckBox.background", UIUtils.BACKGROUND);
        put("CheckBox.foreground", UIUtils.TEXT);
        UIManager.put("CheckBox.font", UIUtils.font(13, Font.PLAIN));
        put("ComboBox.disabledBackground", UIUtils.BACKGROUND);
        put("ComboBox.disabledForeground", UIUtils.MUTED);
        put("Table.focusCellBackground", UIUtils.SURFACE_LIGHT);
        UIManager.put("Table.focusCellHighlightBorder", BorderFactory.createEmptyBorder());
    }

    private static void put(String key, Color color) {
        UIManager.put(key, new ColorUIResource(color));
    }

    public static void styleScrollPane(JScrollPane scrollPane) {
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setOpaque(false);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(16);
        for (JScrollBar bar : new JScrollBar[] {
                scrollPane.getVerticalScrollBar(), scrollPane.getHorizontalScrollBar() }) {
            for (java.awt.Component part : bar.getComponents()) {
                part.setBackground(UIUtils.MUTED);
            }
        }
    }

    public static <T> void styleCombo(JComboBox<T> combo) {
        combo.setUI(new FlatComboUI());
        combo.setBackground(UIUtils.SURFACE);
        combo.setForeground(UIUtils.TEXT);
        combo.setFont(UIUtils.font(13, Font.PLAIN));
        combo.setBorder(BorderFactory.createLineBorder(UIUtils.BORDER, 1, true));
        combo.setFocusable(false);
        combo.setRenderer(new BasicComboBoxRenderer() {
            @Override
            public Component getListCellRendererComponent(JList list, Object value,
                                                          int index, boolean selected,
                                                          boolean focus) {
                JComponent c = (JComponent) super.getListCellRendererComponent(
                        list, value, index, selected, focus);
                c.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                c.setBackground(selected ? UIUtils.PRIMARY : UIUtils.SURFACE);
                c.setForeground(UIUtils.TEXT);
                return c;
            }
        });
    }

    private static final class FlatComboUI extends BasicComboBoxUI {
        @Override
        protected JButton createArrowButton() {
            JButton button = new JButton() {
                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(UIUtils.MUTED);
                    g.setStroke(new BasicStroke(1.8f));
                    int cx = getWidth() / 2;
                    int cy = getHeight() / 2;
                    Path2D chevron = new Path2D.Double();
                    chevron.moveTo(cx - 4, cy - 2);
                    chevron.lineTo(cx, cy + 2);
                    chevron.lineTo(cx + 4, cy - 2);
                    g.draw(chevron);
                    g.dispose();
                }
            };
            button.setBorder(BorderFactory.createEmptyBorder());
            button.setContentAreaFilled(false);
            button.setFocusable(false);
            button.setPreferredSize(new Dimension(26, 26));
            return button;
        }

        @Override
        public void paintCurrentValueBackground(Graphics g, Rectangle bounds,
                                                boolean hasFocus) {
            g.setColor(UIUtils.SURFACE);
            g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        }

        @Override
        protected Insets getInsets() {
            return new Insets(4, 6, 4, 4);
        }

        @Override
        protected ComboPopup createPopup() {
            BasicComboPopup popup = new BasicComboPopup(comboBox);
            popup.setBorder(BorderFactory.createLineBorder(UIUtils.BORDER));
            return popup;
        }
    }
}
