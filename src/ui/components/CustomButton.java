package ui.components;

import ui.UIUtils;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

public final class CustomButton extends JButton {
    private final Color hoverColor;

    public CustomButton(String text) {
        this(text, UIUtils.PRIMARY);
    }

    public CustomButton(String text, Color color) {
        super(text);
        hoverColor = UIUtils.blend(Color.WHITE, color, 0.08);
        setForeground(UIUtils.TEXT);
        setBackground(color);
        setFont(UIUtils.font(13, java.awt.Font.BOLD));
        setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
        setFocusPainted(false);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    public static CustomButton secondary(String text) {
        return new CustomButton(text, UIUtils.SURFACE_LIGHT);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        Color base = getModel().isRollover() ? hoverColor : getBackground();
        if (!getModel().isEnabled()) {
            base = UIUtils.SURFACE;
        }
        g.setColor(base);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
        if (isFocusOwner()) {
            g.setColor(UIUtils.ACCENT);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
        }
        g.dispose();
        setForeground(isEnabled() ? UIUtils.TEXT : UIUtils.BORDER);
        super.paintComponent(graphics);
    }
}
