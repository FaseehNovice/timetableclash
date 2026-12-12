package ui;

import model.CourseCatalog;
import model.Offering;
import model.TimetableItem;
import ui.components.PayloadTransferHandler;

import javax.swing.JComponent;
import javax.swing.TransferHandler;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Weekly grid (days as rows, teaching hours as half-hour columns). It scales to the space
 * it is given, so it never scrolls. Session blocks can be dragged to another
 * offered slot; while dragging, every slot where the course is offered is
 * highlighted. Overlapping sessions are drawn side by side in red.
 */
public final class TimetableGrid extends JComponent {
    private static final LocalTime START = model.TeachingDay.START;
    private static final int SLOT_MINUTES = 30;
    private static final int SLOTS = (int) (Duration.between(
            model.TeachingDay.START, model.TeachingDay.END).toMinutes() / SLOT_MINUTES);
    private static final int LEFT = 96;
    private static final int TOP = 30;
    private static final int RIGHT_PAD = 10;
    private static final int BOTTOM_PAD = 8;

    private final PayloadTransferHandler exportHandler;
    private List<TimetableItem> items = List.of();
    private Set<TimetableItem> clashing = Set.of();
    private CourseCatalog catalog;
    private DropHandler dropHandler;

    private DragPayload activeDrag;
    private Offering hoverOffering;
    private TimetableItem draggedItem;
    private TimetableItem pressedItem;
    private Point pressPoint;
    private String emptyMessage = "Select courses on the left to build your timetable.";

    public interface DropHandler {
        /** Returns true when the drop changed the timetable. */
        boolean drop(DragPayload payload, Offering offeringAtDropPoint);
    }

    public TimetableGrid() {
        setOpaque(true);
        setMinimumSize(new Dimension(500, 260));
        new DropTarget(this, DnDConstants.ACTION_COPY_OR_MOVE, new DropListener(), true);
        exportHandler = new PayloadTransferHandler(
                () -> pressedItem == null ? null
                        : DragPayload.session(pressedItem).encode(),
                TransferHandler.MOVE,
                () -> {
                    draggedItem = null;
                    pressedItem = null;
                    repaint();
                });
        // Our DropTarget is kept: Swing only replaces drop targets it installed itself.
        setTransferHandler(exportHandler);

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                setCursor(Cursor.getPredefinedCursor(itemAt(event.getPoint()) != null
                        ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
            }

            @Override
            public void mousePressed(MouseEvent event) {
                pressPoint = event.getPoint();
                pressedItem = itemAt(pressPoint);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (pressedItem != null && pressPoint != null
                        && pressPoint.distance(event.getPoint()) > 4
                        && draggedItem == null) {
                    draggedItem = pressedItem;
                    Rectangle rect = computeLayout().get(pressedItem);
                    if (rect != null) {
                        exportHandler.setDragImage(blockImage(pressedItem, rect));
                        exportHandler.setDragImageOffset(new Point(
                                rect.x - pressPoint.x, rect.y - pressPoint.y));
                    }
                    exportHandler.exportAsDrag(TimetableGrid.this, event,
                            TransferHandler.MOVE);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (draggedItem == null) {
                    pressedItem = null;
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setData(CourseCatalog courseCatalog, List<TimetableItem> timetableItems,
                        Set<TimetableItem> clashingItems) {
        catalog = courseCatalog;
        items = List.copyOf(timetableItems);
        clashing = new HashSet<>(clashingItems);
        repaint();
    }

    public void setDropHandler(DropHandler handler) {
        dropHandler = handler;
    }

    public void setEmptyMessage(String message) {
        emptyMessage = message;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(900, 420);
    }

    // ---------------------------------------------------------------- geometry

    private double slotWidth() {
        return (getWidth() - LEFT - RIGHT_PAD) / (double) SLOTS;
    }

    private double rowHeight() {
        return (getHeight() - TOP - BOTTOM_PAD) / (double) UIUtils.DAYS.length;
    }

    private double xFor(LocalTime time) {
        double minutes = Duration.between(START, time).toMinutes();
        return LEFT + minutes / SLOT_MINUTES * slotWidth();
    }

    private Rectangle slotRect(Offering offering) {
        int day = UIUtils.dayIndex(offering.dayOfWeek());
        if (day < 0) {
            return null;
        }
        int x1 = (int) Math.round(xFor(offering.startTime()));
        int x2 = (int) Math.round(xFor(offering.endTime()));
        int y1 = (int) Math.round(TOP + day * rowHeight());
        int y2 = (int) Math.round(TOP + (day + 1) * rowHeight());
        return new Rectangle(x1, y1, x2 - x1, y2 - y1);
    }

    /** Block rectangles; overlapping sessions share the row in separate lanes. */
    private Map<TimetableItem, Rectangle> computeLayout() {
        Map<TimetableItem, Rectangle> layout = new LinkedHashMap<>();
        for (int day = 0; day < UIUtils.DAYS.length; day++) {
            final int dayIndex = day;
            List<TimetableItem> dayItems = new ArrayList<>(items.stream()
                    .filter(item -> UIUtils.dayIndex(item.offering().dayOfWeek()) == dayIndex)
                    .toList());
            dayItems.sort(Comparator.comparing((TimetableItem item) ->
                    item.offering().startTime()));
            int index = 0;
            while (index < dayItems.size()) {
                // Collect a cluster of transitively overlapping sessions.
                List<TimetableItem> cluster = new ArrayList<>();
                LocalTime clusterEnd = dayItems.get(index).offering().endTime();
                while (index < dayItems.size()
                        && (cluster.isEmpty()
                        || dayItems.get(index).offering().startTime().isBefore(clusterEnd))) {
                    TimetableItem item = dayItems.get(index);
                    cluster.add(item);
                    if (item.offering().endTime().isAfter(clusterEnd)) {
                        clusterEnd = item.offering().endTime();
                    }
                    index++;
                }
                List<LocalTime> laneEnds = new ArrayList<>();
                Map<TimetableItem, Integer> lanes = new LinkedHashMap<>();
                for (TimetableItem item : cluster) {
                    int lane = 0;
                    while (lane < laneEnds.size()
                            && laneEnds.get(lane).isAfter(item.offering().startTime())) {
                        lane++;
                    }
                    if (lane == laneEnds.size()) {
                        laneEnds.add(item.offering().endTime());
                    } else {
                        laneEnds.set(lane, item.offering().endTime());
                    }
                    lanes.put(item, lane);
                }
                int laneCount = laneEnds.size();
                for (Map.Entry<TimetableItem, Integer> entry : lanes.entrySet()) {
                    Rectangle base = slotRect(entry.getKey().offering());
                    if (base == null) {
                        continue;
                    }
                    double laneHeight = base.height / (double) laneCount;
                    int y = (int) Math.round(base.y + entry.getValue() * laneHeight);
                    int h = (int) Math.round(laneHeight);
                    layout.put(entry.getKey(), new Rectangle(
                            base.x + 2, y + 3, base.width - 4, h - 6));
                }
            }
        }
        return layout;
    }

    private TimetableItem itemAt(Point point) {
        TimetableItem found = null;
        for (Map.Entry<TimetableItem, Rectangle> entry : computeLayout().entrySet()) {
            if (entry.getValue().contains(point)) {
                found = entry.getKey();
            }
        }
        return found;
    }

    private Set<Long> placedOfferingIds() {
        Set<Long> ids = new HashSet<>();
        items.forEach(item -> ids.add(item.offering().id()));
        return ids;
    }

    /** Offered slots of the dragged course that can be a drop target. */
    private List<Offering> offeredSlots() {
        if (activeDrag == null || catalog == null) {
            return List.of();
        }
        Set<Long> placed = placedOfferingIds();
        return catalog.offeringsFor(activeDrag.courseId()).stream()
                .filter(offering -> !placed.contains(offering.id()))
                .filter(offering -> activeDrag.kind() == DragPayload.Kind.COURSE
                        || offering.requirementId() == activeDrag.requirementId())
                .toList();
    }

    /** The dragged course's offering under the point, or null if not offered there. */
    private Offering offeringAt(Point point) {
        if (activeDrag == null || catalog == null || point == null) {
            return null;
        }
        int day = (int) Math.floor((point.y - TOP) / rowHeight());
        if (day < 0 || day >= UIUtils.DAYS.length || point.x < LEFT) {
            return null;
        }
        double minutes = (point.x - LEFT) / slotWidth() * SLOT_MINUTES;
        LocalTime time = START.plusMinutes((long) Math.floor(minutes));
        Set<Long> placed = placedOfferingIds();
        return catalog.offeringsFor(activeDrag.courseId()).stream()
                .filter(offering -> UIUtils.dayIndex(offering.dayOfWeek()) == day)
                .filter(offering -> !time.isBefore(offering.startTime())
                        && time.isBefore(offering.endTime()))
                .min(Comparator
                        .comparing((Offering offering) ->
                                activeDrag.kind() == DragPayload.Kind.SESSION
                                        && offering.requirementId() != activeDrag.requirementId())
                        .thenComparing(offering -> placed.contains(offering.id()))
                        .thenComparingLong(offering -> Math.abs(Duration.between(
                                offering.startTime(), time).toMinutes())))
                .orElse(null);
    }

    // ---------------------------------------------------------------- painting

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(UIUtils.SURFACE);
        g.fillRect(0, 0, getWidth(), getHeight());
        paintGridLines(g);

        List<Offering> offered = offeredSlots();
        for (Offering offering : offered) {
            Rectangle rect = slotRect(offering);
            if (rect != null) {
                g.setColor(UIUtils.alpha(UIUtils.OFFERED, 45));
                g.fillRoundRect(rect.x + 2, rect.y + 3, rect.width - 4, rect.height - 6, 10, 10);
            }
        }

        Map<TimetableItem, Rectangle> layout = computeLayout();
        for (Map.Entry<TimetableItem, Rectangle> entry : layout.entrySet()) {
            paintBlock(g, entry.getKey(), entry.getValue(),
                    entry.getKey().equals(draggedItem));
        }

        Strokes dashed = new Strokes();
        for (Offering offering : offered) {
            Rectangle rect = slotRect(offering);
            if (rect == null) {
                continue;
            }
            boolean hovered = hoverOffering != null && hoverOffering.id() == offering.id();
            if (hovered) {
                g.setColor(UIUtils.alpha(UIUtils.OFFERED, 120));
                g.fillRoundRect(rect.x + 2, rect.y + 3, rect.width - 4, rect.height - 6, 10, 10);
            }
            g.setColor(hovered ? UIUtils.TEXT : UIUtils.OFFERED);
            g.setStroke(hovered ? dashed.solid : dashed.dash);
            g.drawRoundRect(rect.x + 2, rect.y + 3, rect.width - 5, rect.height - 7, 10, 10);
            g.setFont(UIUtils.font(10, Font.BOLD));
            g.setColor(UIUtils.alpha(UIUtils.TEXT, hovered ? 255 : 200));
            String label = UIUtils.sessionLabel(offering.sessionType()) + " · "
                    + UIUtils.timeRange(offering.startTime(), offering.endTime());
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(UIUtils.ellipsize(label, metrics, rect.width - 14),
                    rect.x + 8, rect.y + rect.height - 10);
        }

        if (items.isEmpty() && activeDrag == null && emptyMessage != null) {
            g.setFont(UIUtils.font(15, Font.PLAIN));
            g.setColor(UIUtils.MUTED);
            FontMetrics metrics = g.getFontMetrics();
            int x = LEFT + (getWidth() - LEFT - metrics.stringWidth(emptyMessage)) / 2;
            g.drawString(emptyMessage, Math.max(LEFT + 8, x), getHeight() / 2);
        }
        g.dispose();
    }

    private void paintGridLines(Graphics2D g) {
        double rowH = rowHeight();
        for (int day = 0; day < UIUtils.DAYS.length; day++) {
            int y = (int) Math.round(TOP + day * rowH);
            int h = (int) Math.round(TOP + (day + 1) * rowH) - y;
            if (day % 2 == 1) {
                g.setColor(UIUtils.blend(UIUtils.SURFACE_LIGHT, UIUtils.SURFACE, 0.25));
                g.fillRect(LEFT, y, getWidth() - LEFT - RIGHT_PAD, h);
            }
            g.setFont(UIUtils.font(13, Font.BOLD));
            g.setColor(UIUtils.TEXT);
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(UIUtils.titleCase(UIUtils.DAYS[day]), 14,
                    y + (h - metrics.getHeight()) / 2 + metrics.getAscent());
        }

        g.setFont(UIUtils.font(11, Font.BOLD));
        FontMetrics metrics = g.getFontMetrics();
        int bottom = (int) Math.round(TOP + UIUtils.DAYS.length * rowH);
        for (int slot = 0; slot <= SLOTS; slot++) {
            int x = (int) Math.round(LEFT + slot * slotWidth());
            boolean hour = slot % 2 == 0;
            g.setColor(hour ? UIUtils.BORDER : UIUtils.alpha(UIUtils.BORDER, 90));
            g.drawLine(x, TOP, x, bottom);
            if (hour) {
                String label = UIUtils.formatTime(START.plusMinutes((long) slot * SLOT_MINUTES));
                int width = metrics.stringWidth(label);
                int labelX = slot == 0 ? x : slot == SLOTS ? x - width : x - width / 2;
                g.setColor(UIUtils.MUTED);
                g.drawString(label, labelX, TOP - 10);
            }
        }
        g.setColor(UIUtils.BORDER);
        for (int day = 0; day <= UIUtils.DAYS.length; day++) {
            int y = (int) Math.round(TOP + day * rowH);
            g.drawLine(LEFT, y, getWidth() - RIGHT_PAD, y);
        }
    }

    private void paintBlock(Graphics2D g, TimetableItem item, Rectangle rect, boolean faded) {
        Offering offering = item.offering();
        boolean clash = clashing.contains(item);
        Color color = clash ? UIUtils.CLASH
                : "LAB".equalsIgnoreCase(offering.sessionType()) ? UIUtils.LAB : UIUtils.THEORY;
        Composite original = g.getComposite();
        if (faded) {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        }
        g.setColor(color);
        g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);
        g.setColor(UIUtils.blend(Color.BLACK, color, 0.25));
        g.fillRoundRect(rect.x, rect.y, 4, rect.height, 4, 4);
        if (clash) {
            g.setColor(new Color(254, 202, 202));
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2, 10, 10);
        }

        Shape clip = g.getClip();
        g.clipRect(rect.x + 8, rect.y + 2, rect.width - 12, rect.height - 4);
        int textWidth = rect.width - 16;
        String title = catalog == null ? offering.courseTitle()
                : catalog.courseTitle(item.courseId());
        String[] lines = {
                title,
                offering.teacherName(),
                offering.roomName() + " · " + offering.sectionLabel()
                        + " · " + UIUtils.timeRange(offering.startTime(), offering.endTime()),
                clash ? "CLASH" : null
        };
        Font[] fonts = {
                UIUtils.font(12, Font.BOLD),
                UIUtils.font(11, Font.PLAIN),
                UIUtils.font(10, Font.PLAIN),
                UIUtils.font(10, Font.BOLD)
        };
        int y = rect.y + 4;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i] == null) {
                continue;
            }
            FontMetrics metrics = g.getFontMetrics(fonts[i]);
            if (y + metrics.getHeight() > rect.y + rect.height - 2 && i > 0) {
                break;
            }
            g.setFont(fonts[i]);
            g.setColor(i == 0 || i == 3 ? UIUtils.TEXT : UIUtils.alpha(UIUtils.TEXT, 215));
            g.drawString(UIUtils.ellipsize(lines[i], metrics, textWidth),
                    rect.x + 10, y + metrics.getAscent());
            y += metrics.getHeight();
        }
        g.setClip(clip);
        g.setComposite(original);
    }

    private BufferedImage blockImage(TimetableItem item, Rectangle rect) {
        BufferedImage image = new BufferedImage(Math.max(1, rect.width),
                Math.max(1, rect.height), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
        paintBlock(g, item, new Rectangle(0, 0, rect.width, rect.height), false);
        g.dispose();
        return image;
    }

    private static final class Strokes {
        private final BasicStroke dash = new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_ROUND, 10f, new float[]{6f, 4f}, 0f);
        private final BasicStroke solid = new BasicStroke(2f);
    }

    // ---------------------------------------------------------------- drop target

    private static DragPayload read(Transferable transferable) {
        try {
            if (transferable != null
                    && transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                return DragPayload.decode(
                        (String) transferable.getTransferData(DataFlavor.stringFlavor));
            }
        } catch (Exception ignored) {
            // Not one of our payloads.
        }
        return null;
    }

    private void clearDrag() {
        activeDrag = null;
        hoverOffering = null;
        repaint();
    }

    private final class DropListener extends DropTargetAdapter {
        @Override
        public void dragEnter(DropTargetDragEvent event) {
            activeDrag = read(event.getTransferable());
            if (activeDrag == null) {
                event.rejectDrag();
                return;
            }
            event.acceptDrag(event.getDropAction());
            hoverOffering = offeringAt(event.getLocation());
            repaint();
        }

        @Override
        public void dragOver(DropTargetDragEvent event) {
            if (activeDrag == null) {
                activeDrag = read(event.getTransferable());
            }
            if (activeDrag == null) {
                event.rejectDrag();
                return;
            }
            event.acceptDrag(event.getDropAction());
            Offering hovered = offeringAt(event.getLocation());
            if (hovered != hoverOffering) {
                hoverOffering = hovered;
                repaint();
            }
        }

        @Override
        public void dragExit(DropTargetEvent event) {
            clearDrag();
        }

        @Override
        public void drop(DropTargetDropEvent event) {
            DragPayload payload = read(event.getTransferable());
            if (payload == null) {
                event.rejectDrop();
                clearDrag();
                return;
            }
            event.acceptDrop(event.getDropAction());
            activeDrag = payload;
            Offering target = offeringAt(event.getLocation());
            boolean changed = dropHandler != null && dropHandler.drop(payload, target);
            event.dropComplete(changed);
            clearDrag();
        }
    }
}
