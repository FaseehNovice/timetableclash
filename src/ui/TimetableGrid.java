package ui;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.CourseCatalog;
import model.ClassPeriods;
import model.TeachingDay;
import model.TimetableItem;
import model.TimetableSlot;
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
import java.time.LocalTime;
import java.util.Comparator;
import java.util.function.Supplier;

public final class TimetableGrid extends JComponent {
    private static final LocalTime START = TeachingDay.START;
    private static final int SLOT_MINUTES = 30;
    // The axis shows the class periods (09:00, 10:30, 12:00, 13:30, 15:00;
    // the day ends 16:30), in half-hour columns, three per period. It runs
    // later only when a class of the intake does.
    private static final int PERIOD_COLUMNS = ClassPeriods.LENGTH_MINUTES / SLOT_MINUTES;
    private static final int DAY_COLUMNS = TeachingDay.minutesBetween(
            START, ClassPeriods.DAY_END) / SLOT_MINUTES;
    private int columns = DAY_COLUMNS;
    private static final int DAYS = TeachingDay.dayCount();
    private static final int LEFT = 96;
    private static final int TOP = 30;
    private static final int RIGHT_PAD = 10;
    private static final int BOTTOM_PAD = 8;
    private static final int MIN_SLOT_WIDTH = 34;
    private static final int MIN_ROW_HEIGHT = 48;

    private final PayloadTransferHandler exportHandler;
    private ArrayList<TimetableItem> items = new ArrayList<>();
    private HashSet<TimetableItem> clashing = new HashSet<>();
    private CourseCatalog catalog;
    private DropHandler dropHandler;

    private DragPayload activeDrag;
    private TimetableSlot hoverSlot;
    private TimetableItem draggedItem;
    private TimetableItem pressedItem;
    private Point pressPoint;
    private String emptyMessage = "Select courses on the left to build your timetable.";

    public interface DropHandler {
        boolean drop(DragPayload payload, TimetableSlot slotAtDropPoint);
    }

    public TimetableGrid() {
        setOpaque(true);
        new DropTarget(this, DnDConstants.ACTION_COPY_OR_MOVE, new DropListener(), true);
        Supplier<String> payload = new Supplier<String>() {
            @Override
            public String get() {
                return pressedItem == null ? null : DragPayload.session(pressedItem).encode();
            }
        };
        Runnable dragFinished = new Runnable() {
            @Override
            public void run() {
                draggedItem = null;
                pressedItem = null;
                repaint();
            }
        };
        exportHandler = new PayloadTransferHandler(payload, TransferHandler.MOVE, dragFinished);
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

    public void setData(CourseCatalog courseCatalog, ArrayList<TimetableItem> timetableItems,
                        ArrayList<TimetableItem> clashingItems) {
        catalog = courseCatalog;
        items = timetableItems.copy();
        clashing = new HashSet<>();
        for (TimetableItem item : clashingItems) {
            clashing.add(item);
        }
        LocalTime end = ClassPeriods.DAY_END;
        if (catalog != null) {
            for (TimetableSlot slot : catalog.slots()) {
                if (slot.endTime().isAfter(end)) {
                    end = slot.endTime();
                }
            }
        }
        for (TimetableItem item : items) {
            if (item.slot().endTime().isAfter(end)) {
                end = item.slot().endTime();
            }
        }
        if (end.isAfter(TeachingDay.END)) {
            end = TeachingDay.END;
        }
        int wanted = (TeachingDay.minutesBetween(START, end) + SLOT_MINUTES - 1) / SLOT_MINUTES;
        if (wanted != columns) {
            columns = wanted;
            revalidate();
        }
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
        return new Dimension(LEFT + columns * MIN_SLOT_WIDTH + RIGHT_PAD,
                TOP + DAYS * MIN_ROW_HEIGHT + BOTTOM_PAD);
    }

    private double slotWidth() {
        return (getWidth() - LEFT - RIGHT_PAD) / (double) columns;
    }

    private double rowHeight() {
        return (getHeight() - TOP - BOTTOM_PAD) / (double) DAYS;
    }

    private double xFor(LocalTime time) {
        double minutes = TeachingDay.minutesBetween(START, time);
        return LEFT + minutes / SLOT_MINUTES * slotWidth();
    }

    private Rectangle slotRect(TimetableSlot slot) {
        int day = TeachingDay.indexOf(slot.dayOfWeek());
        if (day < 0) {
            return null;
        }
        int x1 = (int) Math.round(xFor(slot.startTime()));
        int x2 = (int) Math.round(xFor(slot.endTime()));
        int y1 = (int) Math.round(TOP + day * rowHeight());
        int y2 = (int) Math.round(TOP + (day + 1) * rowHeight());
        return new Rectangle(x1, y1, x2 - x1, y2 - y1);
    }

    private HashMap<TimetableItem, Rectangle> computeLayout() {
        HashMap<TimetableItem, Rectangle> layout = new HashMap<>();
        for (int day = 0; day < DAYS; day++) {
            ArrayList<TimetableItem> dayItems = new ArrayList<>();
            for (TimetableItem item : items) {
                if (TeachingDay.indexOf(item.slot().dayOfWeek()) == day) {
                    dayItems.add(item);
                }
            }
            dayItems.sort(new Comparator<TimetableItem>() {
                @Override
                public int compare(TimetableItem a, TimetableItem b) {
                    return a.slot().startTime().compareTo(b.slot().startTime());
                }
            });
            int index = 0;
            while (index < dayItems.size()) {
                ArrayList<TimetableItem> cluster = new ArrayList<>();
                LocalTime clusterEnd = dayItems.get(index).slot().endTime();
                while (index < dayItems.size()
                        && (cluster.isEmpty()
                        || dayItems.get(index).slot().startTime().isBefore(clusterEnd))) {
                    TimetableItem item = dayItems.get(index);
                    cluster.add(item);
                    if (item.slot().endTime().isAfter(clusterEnd)) {
                        clusterEnd = item.slot().endTime();
                    }
                    index++;
                }
                ArrayList<LocalTime> laneEnds = new ArrayList<>();
                int[] lanes = new int[cluster.size()];
                for (int i = 0; i < cluster.size(); i++) {
                    TimetableSlot slot = cluster.get(i).slot();
                    int lane = 0;
                    while (lane < laneEnds.size() && laneEnds.get(lane).isAfter(slot.startTime())) {
                        lane++;
                    }
                    if (lane == laneEnds.size()) {
                        laneEnds.add(slot.endTime());
                    } else {
                        laneEnds.replace(lane, slot.endTime());
                    }
                    lanes[i] = lane;
                }
                int laneCount = laneEnds.size();
                for (int i = 0; i < cluster.size(); i++) {
                    Rectangle base = slotRect(cluster.get(i).slot());
                    if (base == null) {
                        continue;
                    }
                    double laneHeight = base.height / (double) laneCount;
                    int y = (int) Math.round(base.y + lanes[i] * laneHeight);
                    int h = (int) Math.round(laneHeight);
                    layout.put(cluster.get(i), new Rectangle(
                            base.x + 2, y + 3, base.width - 4, h - 6));
                }
            }
        }
        return layout;
    }

    private TimetableItem itemAt(Point point) {
        HashMap<TimetableItem, Rectangle> layout = computeLayout();
        TimetableItem found = null;
        for (TimetableItem item : layout.keys()) {
            if (layout.get(item).contains(point)) {
                found = item;
            }
        }
        return found;
    }

    private HashSet<Integer> placedSlotIds() {
        HashSet<Integer> ids = new HashSet<>();
        for (TimetableItem item : items) {
            ids.add(item.slot().id());
        }
        return ids;
    }

    private ArrayList<TimetableSlot> offeredSlots() {
        ArrayList<TimetableSlot> offered = new ArrayList<>();
        if (activeDrag == null || catalog == null) {
            return offered;
        }
        HashSet<Integer> placed = placedSlotIds();
        for (TimetableSlot slot : catalog.slotsFor(activeDrag.courseId())) {
            if (!placed.contains(slot.id())
                    && (activeDrag.kind() == DragPayload.Kind.COURSE
                    || slot.labTheoryId() == activeDrag.labTheoryId())) {
                offered.add(slot);
            }
        }
        return offered;
    }

    private TimetableSlot slotAt(Point point) {
        if (activeDrag == null || catalog == null || point == null) {
            return null;
        }
        int day = (int) Math.floor((point.y - TOP) / rowHeight());
        if (day < 0 || day >= DAYS || point.x < LEFT) {
            return null;
        }
        double minutes = (point.x - LEFT) / slotWidth() * SLOT_MINUTES;
        LocalTime time = START.plusMinutes((int) Math.floor(minutes));
        HashSet<Integer> placed = placedSlotIds();
        ArrayList<TimetableSlot> under = new ArrayList<>();
        for (TimetableSlot slot : catalog.slotsFor(activeDrag.courseId())) {
            if (TeachingDay.indexOf(slot.dayOfWeek()) == day
                    && !time.isBefore(slot.startTime()) && time.isBefore(slot.endTime())) {
                under.add(slot);
            }
        }
        if (under.isEmpty()) {
            return null;
        }
        under.sort(new Comparator<TimetableSlot>() {
            @Override
            public int compare(TimetableSlot a, TimetableSlot b) {
                int result = Boolean.compare(otherPart(a), otherPart(b));
                if (result == 0) {
                    result = Boolean.compare(placed.contains(a.id()), placed.contains(b.id()));
                }
                if (result == 0) {
                    result = Integer.compare(
                            Math.abs(TeachingDay.minutesBetween(a.startTime(), time)),
                            Math.abs(TeachingDay.minutesBetween(b.startTime(), time)));
                }
                return result;
            }
        });
        return under.get(0);
    }

    private boolean otherPart(TimetableSlot slot) {
        return activeDrag.kind() == DragPayload.Kind.SESSION
                && slot.labTheoryId() != activeDrag.labTheoryId();
    }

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

        ArrayList<TimetableSlot> offered = offeredSlots();
        for (TimetableSlot slot : offered) {
            Rectangle rect = slotRect(slot);
            if (rect != null) {
                g.setColor(UIUtils.alpha(UIUtils.OFFERED, 45));
                g.fillRoundRect(rect.x + 2, rect.y + 3, rect.width - 4, rect.height - 6, 10, 10);
            }
        }

        HashMap<TimetableItem, Rectangle> layout = computeLayout();
        for (TimetableItem item : layout.keys()) {
            paintBlock(g, item, layout.get(item), item.equals(draggedItem));
        }

        Strokes strokes = new Strokes();
        for (TimetableSlot slot : offered) {
            Rectangle rect = slotRect(slot);
            if (rect == null) {
                continue;
            }
            boolean hovered = hoverSlot != null && hoverSlot.id() == slot.id();
            if (hovered) {
                g.setColor(UIUtils.alpha(UIUtils.OFFERED, 120));
                g.fillRoundRect(rect.x + 2, rect.y + 3, rect.width - 4, rect.height - 6, 10, 10);
            }
            g.setColor(hovered ? UIUtils.TEXT : UIUtils.OFFERED);
            g.setStroke(hovered ? strokes.solid : strokes.dash);
            g.drawRoundRect(rect.x + 2, rect.y + 3, rect.width - 5, rect.height - 7, 10, 10);
            g.setFont(UIUtils.font(10, Font.BOLD));
            g.setColor(UIUtils.alpha(UIUtils.TEXT, hovered ? 255 : 200));
            String label = UIUtils.sessionLabel(slot.sessionType()) + " · "
                    + UIUtils.timeRange(slot.startTime(), slot.endTime());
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
        for (int day = 0; day < DAYS; day++) {
            int y = (int) Math.round(TOP + day * rowH);
            int h = (int) Math.round(TOP + (day + 1) * rowH) - y;
            if (day % 2 == 1) {
                g.setColor(UIUtils.blend(UIUtils.SURFACE_LIGHT, UIUtils.SURFACE, 0.25));
                g.fillRect(LEFT, y, getWidth() - LEFT - RIGHT_PAD, h);
            }
            g.setFont(UIUtils.font(13, Font.BOLD));
            g.setColor(UIUtils.TEXT);
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(UIUtils.titleCase(TeachingDay.day(day)), 14,
                    y + (h - metrics.getHeight()) / 2 + metrics.getAscent());
        }

        g.setFont(UIUtils.font(11, Font.BOLD));
        FontMetrics metrics = g.getFontMetrics();
        int bottom = (int) Math.round(TOP + DAYS * rowH);
        // A line and a label at every period start; faint half-hour lines.
        for (int slot = 0; slot <= columns; slot++) {
            int x = (int) Math.round(LEFT + slot * slotWidth());
            boolean period = slot % PERIOD_COLUMNS == 0;
            g.setColor(period ? UIUtils.BORDER : UIUtils.alpha(UIUtils.BORDER, 60));
            g.drawLine(x, TOP, x, bottom);
            if (period || slot == columns && columns % PERIOD_COLUMNS >= 2) {
                String label = UIUtils.formatTime(START.plusMinutes(slot * SLOT_MINUTES));
                int width = metrics.stringWidth(label);
                int labelX = slot == 0 ? x : slot == columns ? x - width : x - width / 2;
                g.setColor(UIUtils.MUTED);
                g.drawString(label, labelX, TOP - 10);
            }
        }
        g.setColor(UIUtils.BORDER);
        for (int day = 0; day <= DAYS; day++) {
            int y = (int) Math.round(TOP + day * rowH);
            g.drawLine(LEFT, y, getWidth() - RIGHT_PAD, y);
        }
    }

    private void paintBlock(Graphics2D g, TimetableItem item, Rectangle rect, boolean faded) {
        TimetableSlot slot = item.slot();
        boolean clash = clashing.contains(item);
        Color color = clash ? UIUtils.CLASH : slot.isLab() ? UIUtils.LAB : UIUtils.THEORY;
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
        String title = catalog == null ? slot.courseTitle() : catalog.courseTitle(item.courseId());
        String[] lines = {
                title,
                slot.teacherName(),
                slot.sectionName() + " · " + UIUtils.timeRange(slot.startTime(), slot.endTime()),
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

    private static DragPayload read(Transferable transferable) {
        try {
            if (transferable != null
                    && transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                return DragPayload.decode(
                        (String) transferable.getTransferData(DataFlavor.stringFlavor));
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void clearDrag() {
        activeDrag = null;
        hoverSlot = null;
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
            hoverSlot = slotAt(event.getLocation());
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
            TimetableSlot hovered = slotAt(event.getLocation());
            if (hovered != hoverSlot) {
                hoverSlot = hovered;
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
            TimetableSlot target = slotAt(event.getLocation());
            boolean changed = dropHandler != null && dropHandler.drop(payload, target);
            event.dropComplete(changed);
            clearDrag();
        }
    }
}
