package ui.admin;

import ui.UIUtils;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// A small spinner with a label, shown while database work runs.
public final class BusyIndicator extends JComponent {
    private final Timer timer;
    private int angle;
    private int users;
    private String text = "Working…";

    public BusyIndicator() {
        setOpaque(false);
        timer = new Timer(40, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                angle = (angle + 18) % 360;
                repaint();
            }
        });
    }

    public void start(String label) {
        text = label == null ? "Working…" : label;
        users++;
        timer.start();
        repaint();
    }

    public void stop() {
        users = Math.max(0, users - 1);
        if (users == 0) {
            timer.stop();
        }
        repaint();
    }

    public boolean isBusy() {
        return users > 0;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(150, 32);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (users == 0) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int size = 16;
        int y = (getHeight() - size) / 2;
        g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(UIUtils.SURFACE_LIGHT);
        g.drawOval(2, y, size, size);
        g.setColor(UIUtils.ACCENT);
        g.drawArc(2, y, size, size, -angle, 100);
        g.setFont(UIUtils.font(12, Font.BOLD));
        g.setColor(UIUtils.MUTED);
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(UIUtils.ellipsize(text, metrics, getWidth() - size - 14), size + 12,
                (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
        g.dispose();
    }
}
