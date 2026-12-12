package ui.components;

import ui.UIUtils;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** Flat rounded button. */
public final class CustomButton extends JButton {
    private final Color hoverColor;

    public CustomButton(String text) {
        this(text, UIUtils.PRIMARY);
    }

    public CustomButton(String text, Color color) {
        super(text);
        hoverColor = UIUtils.blend(Color.WHITE, color, 0.15);
        setForeground(UIUtils.TEXT);
        setBackground(color);
        setFont(UIUtils.font(12, java.awt.Font.BOLD));
        setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        setFocusPainted(false);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    /** A low-emphasis button on the surface color. */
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
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
        g.dispose();
        setForeground(isEnabled() ? UIUtils.TEXT : UIUtils.BORDER);
        super.paintComponent(graphics);
    }
}
