package ui.components;

import model.Course;
import ui.DragPayload;
import ui.UIUtils;

import javax.swing.JComponent;
import javax.swing.TransferHandler;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

public final class CourseCard extends JComponent {
    private static final int HANDLE_WIDTH = 30;
    private static final int PADDING_X = 12;

    private final Course course;
    private final PayloadTransferHandler transferHandler;
    private boolean selected;
    private boolean hover;
    private boolean handleHover;
    private Point pressPoint;
    private boolean pressOnHandle;

    public CourseCard(Course course, Consumer<CourseCard> onToggle) {
        this.course = course;
        setOpaque(false);
        setToolTipText(course.title() + "  ·  " + course.creditHours() + " CH");
        setFont(UIUtils.font(13, java.awt.Font.PLAIN));
        transferHandler = new PayloadTransferHandler(() -> DragPayload.course(course.id()).encode(), TransferHandler.COPY, null);
        setTransferHandler(transferHandler);

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                hover = false;
                handleHover = false;
                repaint();
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                boolean onHandle = onHandle(event.getPoint());
                if (onHandle != handleHover) {
                    handleHover = onHandle;
                    repaint();
                }
                setCursor(Cursor.getPredefinedCursor(onHandle
                        ? Cursor.MOVE_CURSOR : Cursor.HAND_CURSOR));
            }

            @Override
            public void mousePressed(MouseEvent event) {
                pressPoint = event.getPoint();
                pressOnHandle = onHandle(pressPoint);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (pressOnHandle && pressPoint != null
                        && pressPoint.distance(event.getPoint()) > 3) {
                    pressOnHandle = false;
                    transferHandler.setDragImage(snapshot());
                    transferHandler.setDragImageOffset(
                            new Point(-pressPoint.x, -pressPoint.y));
                    transferHandler.exportAsDrag(CourseCard.this, event,
                            TransferHandler.COPY);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (pressPoint != null && !onHandle(pressPoint)
                        && pressPoint.distance(event.getPoint()) <= 4
                        && contains(event.getPoint())) {
                    onToggle.accept(CourseCard.this);
                }
                pressPoint = null;
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public Course course() {
        return course;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean value) {
        if (selected != value) {
            selected = value;
            repaint();
        }
    }

    private boolean onHandle(Point point) {
        return point.x >= getWidth() - HANDLE_WIDTH;
    }

    private BufferedImage snapshot() {
        BufferedImage image = new BufferedImage(Math.max(1, getWidth()),
                Math.max(1, getHeight()), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        paint(g);
        g.dispose();
        return image;
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        return new Dimension(260, 36);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(120, getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();

        g.setColor(selected || hover ? UIUtils.SURFACE_LIGHT : UIUtils.SURFACE);
        g.fillRoundRect(0, 0, w, h, 8, 8);
        if (selected) {
            g.setColor(UIUtils.alpha(UIUtils.TEXT, 20));
            g.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);
            g.setColor(UIUtils.PRIMARY);
            g.fillRoundRect(0, 8, 3, h - 16, 3, 3);
        }

        int handleX = w - HANDLE_WIDTH;
        g.setColor(UIUtils.alpha(UIUtils.BORDER, 160));
        g.drawLine(handleX, 8, handleX, h - 8);
        g.setColor(handleHover ? UIUtils.TEXT : UIUtils.MUTED);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int cx = handleX + HANDLE_WIDTH / 2;
        int cy = h / 2;
        for (int offset = -4; offset <= 4; offset += 4) {
            g.drawLine(cx - 5, cy + offset, cx + 5, cy + offset);
        }

        FontMetrics metrics = g.getFontMetrics(getFont());
        int baseline = (h - metrics.getHeight()) / 2 + metrics.getAscent();
        String credits = course.creditHours() + " CH";
        java.awt.Font monoFont = UIUtils.mono(12);
        int creditsX = handleX - 12 - g.getFontMetrics(monoFont).stringWidth(credits);
        g.setFont(monoFont);
        g.setColor(selected ? UIUtils.TEXT : UIUtils.MUTED);
        g.drawString(credits, creditsX, baseline);

        g.setFont(getFont());
        g.setColor(UIUtils.TEXT);
        g.drawString(UIUtils.ellipsize(course.title(), metrics, creditsX - 12 - PADDING_X),
                PADDING_X, baseline);
        g.dispose();
    }
}
