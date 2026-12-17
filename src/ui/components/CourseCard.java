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
import java.util.function.Supplier;

public final class CourseCard extends JComponent {
    private static final int HANDLE_WIDTH = 30;
    private static final int PADDING_X = 12;

    private final Course course;
    private final PayloadTransferHandler transferHandler;
    private String teacher;
    private boolean selected;
    private boolean hover;
    private boolean handleHover;
    private Point pressPoint;
    private boolean pressOnHandle;

    public CourseCard(Course course, String teacher, Consumer<CourseCard> onToggle) {
        this.course = course;
        this.teacher = teacher;
        setOpaque(false);
        updateToolTip();
        setFont(UIUtils.font(13, java.awt.Font.BOLD));
        transferHandler = new PayloadTransferHandler(new Supplier<String>() {
            @Override
            public String get() {
                return DragPayload.course(course.id()).encode();
            }
        }, TransferHandler.COPY, null);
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

    public void setTeacher(String value) {
        if (value != null && !value.equals(teacher)) {
            teacher = value;
            updateToolTip();
            repaint();
        }
    }

    private void updateToolTip() {
        setToolTipText(course.title() + "  ·  " + course.creditHours() + " CH  ·  " + teacher);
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
        return new Dimension(260, metrics.getHeight() + 12);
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

        g.setColor(selected
                ? UIUtils.blend(UIUtils.PRIMARY, UIUtils.SURFACE, hover ? 0.38 : 0.28)
                : hover ? UIUtils.SURFACE_LIGHT : UIUtils.SURFACE);
        g.fillRoundRect(0, 0, w, h, 10, 10);
        if (selected) {
            g.setColor(UIUtils.PRIMARY);
            g.setStroke(new BasicStroke(1.2f));
            g.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
            g.fillRoundRect(0, 0, 4, h, 4, 4);
        }

        int handleX = w - HANDLE_WIDTH;
        g.setColor(UIUtils.alpha(UIUtils.BORDER, 160));
        g.drawLine(handleX, 5, handleX, h - 5);
        g.setColor(handleHover ? UIUtils.TEXT : UIUtils.MUTED);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int cx = handleX + HANDLE_WIDTH / 2;
        int cy = h / 2;
        for (int offset = -5; offset <= 5; offset += 5) {
            g.drawLine(cx - 6, cy + offset, cx + 6, cy + offset);
        }

        FontMetrics bold = g.getFontMetrics(getFont());
        java.awt.Font plainFont = UIUtils.font(12, java.awt.Font.PLAIN);
        FontMetrics plain = g.getFontMetrics(plainFont);
        int baseline = (h - bold.getHeight()) / 2 + bold.getAscent();
        int right = handleX - 10;

        String credits = course.creditHours() + " CH";
        int creditsWidth = plain.stringWidth(credits);
        int textSpace = right - PADDING_X - creditsWidth - 26;
        int nameWidth = bold.stringWidth(course.title());
        int teacherFull = plain.stringWidth(teacher);
        int teacherMax = Math.max(Math.min(teacherFull, 100), textSpace - nameWidth);
        String teacherText = UIUtils.ellipsize(teacher, plain, teacherMax);
        int teacherWidth = plain.stringWidth(teacherText);

        g.setFont(plainFont);
        g.setColor(UIUtils.MUTED);
        g.drawString(teacherText, right - teacherWidth, baseline);
        int creditsX = right - teacherWidth - 14 - creditsWidth;
        g.setColor(selected ? UIUtils.ACCENT : UIUtils.MUTED);
        g.drawString(credits, creditsX, baseline);

        g.setFont(getFont());
        g.setColor(UIUtils.TEXT);
        int nameMax = creditsX - 12 - PADDING_X;
        g.drawString(UIUtils.ellipsize(course.title(), bold, nameMax),
                PADDING_X, baseline);
        g.dispose();
    }
}
