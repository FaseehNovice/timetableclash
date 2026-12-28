package ui.components;

import ui.UIUtils;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

public final class NotificationComponent extends JComponent {
    public enum Kind { SUCCESS, INFO, WARNING, ERROR }

    private String message = "";
    private Kind kind = Kind.INFO;
    private final Timer timer = new Timer(6000, new ActionListener() {
        @Override
        public void actionPerformed(ActionEvent event) {
            clear();
        }
    });

    public NotificationComponent() {
        setOpaque(false);
        setFont(UIUtils.font(13, java.awt.Font.PLAIN));
        setBorder(BorderFactory.createEmptyBorder());
        timer.setRepeats(false);
    }

    public void show(String text, Kind messageKind) {
        message = text == null ? "" : text;
        kind = messageKind;
        setToolTipText(message.isEmpty() ? null : message);
        timer.restart();
        repaint();
    }

    public void clear() {
        message = "";
        setToolTipText(null);
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(200, 32);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (message.isEmpty()) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Color color = switch (kind) {
            case SUCCESS -> UIUtils.SUCCESS;
            case INFO -> UIUtils.PRIMARY;
            case WARNING -> UIUtils.WARNING;
            case ERROR -> UIUtils.DANGER;
        };
        g.setColor(UIUtils.blend(color, UIUtils.SURFACE, 0.12));
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
        g.setColor(color);
        g.fillRoundRect(0, 8, 3, getHeight() - 16, 3, 3);
        g.setFont(getFont());
        g.setColor(UIUtils.TEXT);
        FontMetrics metrics = g.getFontMetrics();
        int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
        g.drawString(UIUtils.ellipsize(message, metrics, getWidth() - 28), 16, y);
        g.dispose();
    }
}
