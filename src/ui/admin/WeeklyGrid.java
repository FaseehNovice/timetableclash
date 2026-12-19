package ui.admin;

import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.AdminSlot;
import model.ClassPeriods;
import model.FreePeriod;
import model.TeachingDay;
import model.TimetableSlot;
import ui.UIUtils;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.function.Consumer;

// A week view (Monday–Saturday) drawn like the optimizer's timetable grid.
// The time axis shows the five class periods (09:00, 10:30, 12:00, 13:30,
// 15:00; the day ends at 16:30); it grows towards 20:00 only when a class
// saved before the periods existed runs later. It shows:
//   - classes (theory blue, lab purple, clashing red),
//   - "busy" classes from elsewhere (grey, e.g. the teacher's other classes),
//   - free periods (teal tint),
//   - a proposed class as a dashed outline (green if it fits, red if not).
// Classes that run in parallel are drawn side by side in lanes.
// Two optional modes keep a busy week readable:
//   - focus: only the given classes are drawn in full colour; the others
//     are dimmed (e.g. the chosen offering inside its section's week);
//   - busy shading: "busy" classes are drawn as a hatched band behind the
//     classes instead of as blocks, so they never take a lane.
public final class WeeklyGrid extends JComponent {
    public enum Label { SECTION, TEACHER }

    // Dragging a class: called while it moves (snapped to period starts) and
    // when it is dropped somewhere else.
    public interface DragHandler {
        void dragging(AdminSlot slot, String day, LocalTime start, LocalTime end);

        void dropped(AdminSlot slot, String day, LocalTime start, LocalTime end);
    }

    // A click on an empty part of the grid: the start of the period clicked.
    public interface CellHandler {
        void clicked(String day, LocalTime time);
    }

    private static final LocalTime START = TeachingDay.START;
    private static final int SLOT_MINUTES = 30;
    private static final int PERIOD_COLUMNS = ClassPeriods.LENGTH_MINUTES / SLOT_MINUTES;
    private static final int DAY_COLUMNS = TeachingDay.minutesBetween(
            START, ClassPeriods.DAY_END) / SLOT_MINUTES;
    private static final int DAYS = TeachingDay.dayCount();
    private static final int LEFT = 96;
    private static final int TOP = 30;
    private static final int RIGHT_PAD = 10;
    private static final int BOTTOM_PAD = 8;

    // Half-hour columns shown: the class periods, more if a class runs later.
    private int columns = DAY_COLUMNS;
    private ArrayList<AdminSlot> slots = new ArrayList<>();
    private ArrayList<AdminSlot> busy = new ArrayList<>();
    private ArrayList<FreePeriod> free = new ArrayList<>();
    private HashSet<Integer> clashing = new HashSet<>();
    private HashSet<Integer> focus = new HashSet<>();
    private boolean busyShading;
    private String baseSection;
    private HashMap<AdminSlot, Rectangle> busyBands = new HashMap<>();
    private int highlighted;
    private String proposalDay;
    private LocalTime proposalStart;
    private LocalTime proposalEnd;
    private boolean proposalOk;
    private Label label = Label.SECTION;
    private String emptyMessage;
    private Consumer<AdminSlot> clickListener;
    private DragHandler dragHandler;
    private CellHandler cellHandler;
    private AdminSlot dragSlot;
    private int pressX;
    private int pressY;
    private int grabMinutes;
    private boolean dragging;
    private boolean justDragged;
    private boolean proposalChecking;
    private String proposalText;
    private HashMap<AdminSlot, Rectangle> layout = new HashMap<>();
    // A combined class (one part, one time, several sections) is drawn once;
    // this maps the drawn slot to every section's slot.
    private HashMap<AdminSlot, ArrayList<AdminSlot>> groups = new HashMap<>();

    public WeeklyGrid() {
        setOpaque(true);
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                boolean onClass = slotAt(event.getX(), event.getY(), false) != null;
                setCursor(Cursor.getPredefinedCursor(onClass && dragHandler != null
                        ? Cursor.MOVE_CURSOR : onClass && clickListener != null
                        || !onClass && cellHandler != null && inGrid(event.getX(), event.getY())
                        ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }

            @Override
            public void mousePressed(MouseEvent event) {
                justDragged = false;
                AdminSlot slot = slotAt(event.getX(), event.getY(), false);
                if (slot != null && dragHandler != null
                        && javax.swing.SwingUtilities.isLeftMouseButton(event)) {
                    dragSlot = slot;
                    pressX = event.getX();
                    pressY = event.getY();
                    grabMinutes = minutesAt(event.getX())
                            - TeachingDay.minutesBetween(START, slot.slot().startTime());
                }
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (dragSlot == null) {
                    return;
                }
                if (!dragging && Math.abs(event.getX() - pressX)
                        + Math.abs(event.getY() - pressY) < 5) {
                    return;
                }
                dragging = true;
                TimetableSlot s = dragSlot.slot();
                int length = TeachingDay.minutesBetween(s.startTime(), s.endTime());
                LocalTime start = nearestPeriodStart(minutesAt(event.getX()) - grabMinutes,
                        length);
                String day = TeachingDay.day(dayAt(event.getY()));
                if (!day.equals(proposalDay) || !start.equals(proposalStart)) {
                    proposalDay = day;
                    proposalStart = start;
                    proposalEnd = start.plusMinutes(length);
                    proposalChecking = true;
                    proposalText = null;
                    repaint();
                    dragHandler.dragging(dragSlot, day, start, proposalEnd);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                AdminSlot slot = dragSlot;
                dragSlot = null;
                if (!dragging || slot == null) {
                    return;
                }
                dragging = false;
                justDragged = true;
                TimetableSlot s = slot.slot();
                boolean moved = proposalDay != null && (!proposalDay.equalsIgnoreCase(
                        s.dayOfWeek()) || !proposalStart.equals(s.startTime()));
                if (moved) {
                    dragHandler.dropped(slot, proposalDay, proposalStart, proposalEnd);
                } else {
                    clearProposal();
                }
            }

            @Override
            public void mouseClicked(MouseEvent event) {
                if (justDragged) {
                    justDragged = false;
                    return;
                }
                AdminSlot slot = slotAt(event.getX(), event.getY(), false);
                if (slot != null && clickListener != null) {
                    clickListener.accept(slot);
                } else if (slot == null && cellHandler != null
                        && inGrid(event.getX(), event.getY())) {
                    cellHandler.clicked(TeachingDay.day(dayAt(event.getY())),
                            ClassPeriods.start(ClassPeriods.periodAt(
                                    START.plusMinutes(minutesAt(event.getX())))));
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setSlots(ArrayList<AdminSlot> classes, HashSet<Integer> clashIds) {
        slots = classes.copy();
        clashing = clashIds == null ? new HashSet<>() : clashIds;
        updateColumns();
        repaint();
    }

    public void setBusy(ArrayList<AdminSlot> others) {
        busy = others.copy();
        updateColumns();
        repaint();
    }

    public void setFree(ArrayList<FreePeriod> periods) {
        free = periods.copy();
        repaint();
    }

    // The class periods, plus whole half hours up to the latest class that
    // runs past 16:30 (saved before the periods existed).
    private void updateColumns() {
        LocalTime end = ClassPeriods.DAY_END;
        ArrayList<AdminSlot> all = slots.copy();
        all.addAll(busy);
        for (AdminSlot slot : all) {
            if (slot.slot().endTime().isAfter(end)) {
                end = slot.slot().endTime();
            }
        }
        if (end.isAfter(TeachingDay.END)) {
            end = TeachingDay.END;
        }
        int minutes = TeachingDay.minutesBetween(START, end);
        int wanted = (minutes + SLOT_MINUTES - 1) / SLOT_MINUTES;
        if (wanted != columns) {
            columns = wanted;
            revalidate();
        }
    }

    // The period start nearest to a dragged position (minutes from 09:00)
    // where a class of this length still ends by 16:30.
    private static LocalTime nearestPeriodStart(int minutes, int length) {
        int best = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < ClassPeriods.COUNT; i++) {
            if (!ClassPeriods.fits(i, length)) {
                continue;
            }
            int distance = Math.abs(i * ClassPeriods.LENGTH_MINUTES - minutes);
            if (distance < bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return ClassPeriods.start(best);
    }

    private static boolean outsidePeriods(TimetableSlot s) {
        return !ClassPeriods.fits(s.startTime(), s.endTime());
    }

    // Classes drawn in full colour; every other class is dimmed. Empty = all.
    public void setFocus(HashSet<Integer> slotIds) {
        focus = slotIds == null ? new HashSet<>() : slotIds;
        repaint();
    }

    public void setBusyShading(boolean on) {
        busyShading = on;
        repaint();
    }

    // The section the grid is about: its classes are labelled by part only,
    // elective group classes also by their group ("G1").
    public void setBaseSection(String section) {
        baseSection = section;
        repaint();
    }

    public void setHighlighted(int slotId) {
        highlighted = slotId;
        repaint();
    }

    public void setProposal(String day, LocalTime start, LocalTime end, boolean ok) {
        setProposal(day, start, end, ok, null);
    }

    // text replaces the default "New class · time" label when given.
    public void setProposal(String day, LocalTime start, LocalTime end, boolean ok,
                            String text) {
        proposalDay = day;
        proposalStart = start;
        proposalEnd = end;
        proposalOk = ok;
        proposalChecking = false;
        proposalText = text;
        repaint();
    }

    // The proposal is being checked: drawn in neutral blue.
    public void setProposalChecking(String day, LocalTime start, LocalTime end) {
        proposalDay = day;
        proposalStart = start;
        proposalEnd = end;
        proposalChecking = true;
        proposalText = null;
        repaint();
    }

    public void clearProposal() {
        proposalDay = null;
        repaint();
    }

    public boolean isDragging() {
        return dragging;
    }

    public void setDragHandler(DragHandler handler) {
        dragHandler = handler;
    }

    public void setCellHandler(CellHandler handler) {
        cellHandler = handler;
    }

    public void setLabel(Label value) {
        label = value;
        repaint();
    }

    public void setEmptyMessage(String message) {
        emptyMessage = message;
        repaint();
    }

    public void setClickListener(Consumer<AdminSlot> listener) {
        clickListener = listener;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(LEFT + columns * 32 + RIGHT_PAD, TOP + DAYS * 62 + BOTTOM_PAD);
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        AdminSlot slot = slotAt(event.getX(), event.getY(), true);
        if (slot == null) {
            for (AdminSlot band : busyBands.keys()) {
                if (busyBands.get(band).contains(event.getX(), event.getY())) {
                    TimetableSlot s = band.slot();
                    return "<html><b>" + s.teacherName() + " is busy</b><br>"
                            + band.courseCode() + " " + UIUtils.sessionLabel(s.sessionType())
                            + " · " + band.intakeName() + " " + s.sectionName() + "<br>"
                            + UIUtils.titleCase(s.dayOfWeek()) + " "
                            + UIUtils.timeRange(s.startTime(), s.endTime()) + "</html>";
                }
            }
            return null;
        }
        TimetableSlot s = slot.slot();
        StringBuilder sections = new StringBuilder();
        for (AdminSlot key : groups.keys()) {
            ArrayList<AdminSlot> members = groups.get(key);
            if (members.contains(slot) && members.size() > 1) {
                for (AdminSlot member : members) {
                    sections.append(sections.length() == 0 ? "" : ", ")
                            .append(member.slot().sectionName());
                }
                sections.insert(0, "Combined class: ");
            }
        }
        if (sections.length() == 0) {
            sections.append(slot.intakeName()).append(" · ").append(s.sectionName());
        }
        return "<html><b>" + slot.courseCode() + " · " + UIUtils.sessionLabel(s.sessionType())
                + "</b><br>" + s.courseTitle() + "<br>" + sections + "<br>"
                + s.teacherName() + "<br>"
                + UIUtils.titleCase(s.dayOfWeek()) + " "
                + UIUtils.timeRange(s.startTime(), s.endTime())
                + (outsidePeriods(s) ? "<br><font color='#f59e0b'>Outside the class periods: "
                + "move it to start at " + ClassPeriods.startsText() + ".</font>" : "")
                + "</html>";
    }

    private AdminSlot slotAt(int x, int y, boolean includeBusy) {
        for (AdminSlot slot : layout.keys()) {
            if (!includeBusy && !slots.contains(slot)) {
                continue;
            }
            if (layout.get(slot).contains(x, y)) {
                return slot;
            }
        }
        return null;
    }

    private boolean inGrid(int x, int y) {
        return x >= LEFT && x < getWidth() - RIGHT_PAD && y >= TOP
                && y < getHeight() - BOTTOM_PAD;
    }

    private int minutesAt(int x) {
        return (int) Math.floor((x - LEFT) / slotWidth() * SLOT_MINUTES);
    }

    private int dayAt(int y) {
        return Math.max(0, Math.min(DAYS - 1, (int) Math.floor((y - TOP) / rowHeight())));
    }

    private double slotWidth() {
        return (getWidth() - LEFT - RIGHT_PAD) / (double) columns;
    }

    private double rowHeight() {
        return (getHeight() - TOP - BOTTOM_PAD) / (double) DAYS;
    }

    private int xFor(LocalTime time) {
        double minutes = TeachingDay.minutesBetween(START, time);
        minutes = Math.max(0, Math.min(columns * SLOT_MINUTES, minutes));
        return (int) Math.round(LEFT + minutes / SLOT_MINUTES * slotWidth());
    }

    private Rectangle band(String day, LocalTime start, LocalTime end) {
        int index = TeachingDay.indexOf(day);
        if (index < 0) {
            return null;
        }
        int y = (int) Math.round(TOP + index * rowHeight());
        int h = (int) Math.round(TOP + (index + 1) * rowHeight()) - y;
        int x = xFor(start);
        return new Rectangle(x, y, Math.max(4, xFor(end) - x), h);
    }

    // Puts overlapping classes of a day side by side, and draws a combined
    // class once.
    private HashMap<AdminSlot, Rectangle> computeLayout() {
        HashMap<AdminSlot, Rectangle> result = new HashMap<>();
        groups = new HashMap<>();
        for (int day = 0; day < DAYS; day++) {
            ArrayList<AdminSlot> today = new ArrayList<>();
            for (AdminSlot slot : slots) {
                if (TeachingDay.indexOf(slot.slot().dayOfWeek()) == day) {
                    today.add(slot);
                }
            }
            for (AdminSlot slot : busyShading ? new ArrayList<AdminSlot>() : busy) {
                if (TeachingDay.indexOf(slot.slot().dayOfWeek()) == day && !today.contains(slot)) {
                    today.add(slot);
                }
            }
            today.sort(new Comparator<AdminSlot>() {
                @Override
                public int compare(AdminSlot a, AdminSlot b) {
                    int byStart = a.slot().startTime().compareTo(b.slot().startTime());
                    return byStart != 0 ? byStart : Integer.compare(a.id(), b.id());
                }
            });
            ArrayList<AdminSlot> drawn = new ArrayList<>();
            for (AdminSlot slot : today) {
                AdminSlot joint = null;
                for (AdminSlot other : drawn) {
                    if (other.slot().labTheoryId() == slot.slot().labTheoryId()
                            && other.slot().teacherId() == slot.slot().teacherId()
                            && other.slot().startTime().equals(slot.slot().startTime())
                            && other.slot().endTime().equals(slot.slot().endTime())
                            && slots.contains(other) == slots.contains(slot)) {
                        joint = other;
                        break;
                    }
                }
                if (joint == null) {
                    drawn.add(slot);
                    ArrayList<AdminSlot> members = new ArrayList<>();
                    members.add(slot);
                    groups.put(slot, members);
                } else {
                    groups.get(joint).add(slot);
                }
            }
            ArrayList<LocalTime> laneEnds = new ArrayList<>();
            HashMap<AdminSlot, Integer> lanes = new HashMap<>();
            for (AdminSlot slot : drawn) {
                int lane = -1;
                for (int i = 0; i < laneEnds.size(); i++) {
                    if (!laneEnds.get(i).isAfter(slot.slot().startTime())) {
                        lane = i;
                        break;
                    }
                }
                if (lane < 0) {
                    laneEnds.add(slot.slot().endTime());
                    lane = laneEnds.size() - 1;
                } else {
                    laneEnds.replace(lane, slot.slot().endTime());
                }
                lanes.put(slot, lane);
            }
            int laneCount = Math.max(1, laneEnds.size());
            for (AdminSlot slot : drawn) {
                Rectangle row = band(slot.slot().dayOfWeek(), slot.slot().startTime(),
                        slot.slot().endTime());
                if (row == null) {
                    continue;
                }
                double laneHeight = (row.height - 6) / (double) laneCount;
                int lane = lanes.get(slot);
                int y = (int) Math.round(row.y + 3 + lane * laneHeight);
                int h = (int) Math.round(row.y + 3 + (lane + 1) * laneHeight) - y - 2;
                result.put(slot, new Rectangle(row.x + 2, y, Math.max(4, row.width - 4),
                        Math.max(8, h)));
            }
        }
        return result;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(UIUtils.SURFACE);
        g.fillRect(0, 0, getWidth(), getHeight());
        paintGridLines(g);

        for (FreePeriod period : free) {
            Rectangle rect = band(period.dayOfWeek(), period.start(), period.end());
            if (rect != null) {
                g.setColor(UIUtils.alpha(UIUtils.OFFERED, 38));
                g.fillRoundRect(rect.x + 2, rect.y + 3, rect.width - 4, rect.height - 6, 10, 10);
            }
        }

        busyBands = new HashMap<>();
        if (busyShading) {
            for (AdminSlot slot : busy) {
                Rectangle rect = band(slot.slot().dayOfWeek(), slot.slot().startTime(),
                        slot.slot().endTime());
                if (rect != null && !slots.contains(slot)) {
                    paintBusyBand(g, rect);
                    busyBands.put(slot, rect);
                }
            }
        }

        layout = computeLayout();
        for (AdminSlot slot : layout.keys()) {
            paintBlock(g, slot, layout.get(slot), !slots.contains(slot));
        }
        // Every section of a combined class answers clicks and tooltips.
        for (AdminSlot slot : groups.keys()) {
            Rectangle rect = layout.get(slot);
            for (AdminSlot member : groups.get(slot)) {
                if (member != slot && rect != null) {
                    layout.put(member, rect);
                }
            }
        }

        if (proposalDay != null && proposalStart != null && proposalEnd != null
                && proposalStart.isBefore(proposalEnd)) {
            Rectangle rect = band(proposalDay, proposalStart, proposalEnd);
            if (rect != null) {
                Color color = proposalChecking ? UIUtils.PRIMARY
                        : proposalOk ? UIUtils.SUCCESS : UIUtils.CLASH;
                g.setColor(UIUtils.alpha(color, 55));
                g.fillRoundRect(rect.x + 1, rect.y + 2, rect.width - 2, rect.height - 4, 10, 10);
                g.setColor(color);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        1f, new float[] {6f, 4f}, 0f));
                g.drawRoundRect(rect.x + 1, rect.y + 2, rect.width - 3, rect.height - 5, 10, 10);
                g.setFont(UIUtils.font(10, Font.BOLD));
                g.setColor(UIUtils.TEXT);
                String label = proposalText != null ? proposalText
                        : proposalChecking ? "Checking…" : proposalOk ? "New class" : "Clash";
                FontMetrics metrics = g.getFontMetrics();
                int room = rect.width - 12;
                String full = label + " · " + UIUtils.timeRange(proposalStart, proposalEnd);
                // Narrow outline: the label on one line, the start time under it.
                if (metrics.stringWidth(full) <= room) {
                    g.drawString(full, rect.x + 7, rect.y + rect.height - 8);
                } else {
                    g.drawString(UIUtils.ellipsize(label, metrics, room), rect.x + 7,
                            rect.y + rect.height - 8 - metrics.getHeight());
                    g.drawString(UIUtils.ellipsize(UIUtils.formatTime(proposalStart), metrics,
                            room), rect.x + 7, rect.y + rect.height - 8);
                }
            }
        }

        if (slots.isEmpty() && busy.isEmpty() && emptyMessage != null) {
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
        if (columns > DAY_COLUMNS) {
            // After 16:30: only classes saved before the periods existed.
            int x = (int) Math.round(LEFT + DAY_COLUMNS * slotWidth());
            g.setColor(UIUtils.alpha(UIUtils.BACKGROUND, 110));
            g.fillRect(x, TOP, getWidth() - RIGHT_PAD - x, bottom - TOP);
        }
        // A line and a label at every period start; faint half-hour lines.
        for (int column = 0; column <= columns; column++) {
            int x = (int) Math.round(LEFT + column * slotWidth());
            boolean period = column % PERIOD_COLUMNS == 0;
            g.setColor(period ? UIUtils.BORDER : UIUtils.alpha(UIUtils.BORDER, 60));
            g.drawLine(x, TOP, x, bottom);
            // The end of a grid that runs past 16:30 gets a label too, when
            // it is not right next to the last period label.
            boolean lastLabel = column == columns && columns % PERIOD_COLUMNS >= 2;
            if (period || lastLabel) {
                String text = UIUtils.formatTime(START.plusMinutes(column * SLOT_MINUTES));
                int width = metrics.stringWidth(text);
                int labelX = column == 0 ? x : column == columns ? x - width : x - width / 2;
                g.setColor(UIUtils.MUTED);
                g.drawString(text, labelX, TOP - 10);
            }
        }
        g.setColor(UIUtils.BORDER);
        for (int day = 0; day <= DAYS; day++) {
            int y = (int) Math.round(TOP + day * rowH);
            g.drawLine(LEFT, y, getWidth() - RIGHT_PAD, y);
        }
    }

    // A hatched, faintly red band: "the teacher teaches elsewhere now".
    private static void paintBusyBand(Graphics2D g, Rectangle rect) {
        Shape clip = g.getClip();
        g.clipRect(rect.x + 1, rect.y + 1, rect.width - 1, rect.height - 1);
        g.setColor(UIUtils.alpha(UIUtils.CLASH, 22));
        g.fillRect(rect.x, rect.y, rect.width, rect.height);
        g.setColor(UIUtils.alpha(UIUtils.CLASH, 70));
        g.setStroke(new BasicStroke(1f));
        for (int x = rect.x - rect.height; x < rect.x + rect.width; x += 8) {
            g.drawLine(x, rect.y + rect.height, x + rect.height, rect.y);
        }
        g.setClip(clip);
    }

    private void paintBlock(Graphics2D g, AdminSlot slot, Rectangle rect, boolean isBusy) {
        TimetableSlot s = slot.slot();
        ArrayList<AdminSlot> members = groups.getOrDefault(slot, new ArrayList<>());
        boolean clash = false;
        boolean highlight = false;
        for (AdminSlot member : members) {
            clash |= clashing.contains(member.id());
            highlight |= member.id() == highlighted;
        }
        boolean dimmed = !isBusy && !focus.isEmpty() && !clash;
        if (dimmed) {
            for (AdminSlot member : members) {
                dimmed &= !focus.contains(member.id());
            }
        }
        Color color = isBusy ? UIUtils.SURFACE_LIGHT
                : clash ? UIUtils.CLASH : s.isLab() ? UIUtils.LAB : UIUtils.THEORY;
        if (dimmed) {
            g.setColor(UIUtils.blend(color, UIUtils.SURFACE, 0.22));
            g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);
            g.setColor(UIUtils.alpha(color, 150));
            g.setStroke(new BasicStroke(1f));
            g.drawRoundRect(rect.x, rect.y, rect.width - 1, rect.height - 1, 10, 10);
        } else {
            g.setColor(color);
            g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);
            g.setColor(isBusy ? UIUtils.BORDER : UIUtils.blend(Color.BLACK, color, 0.25));
            g.fillRoundRect(rect.x, rect.y, 4, rect.height, 4, 4);
        }
        if (clash || highlight) {
            g.setColor(clash ? new Color(254, 202, 202) : UIUtils.TEXT);
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2, 10, 10);
        } else if (!isBusy && outsidePeriods(s)) {
            // Saved before the class periods existed: an amber dashed edge.
            g.setColor(UIUtils.WARNING);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND,
                    1f, new float[] {4f, 3f}, 0f));
            g.drawRoundRect(rect.x + 1, rect.y + 1, rect.width - 2, rect.height - 2, 10, 10);
        }

        Shape clip = g.getClip();
        boolean tiny = rect.width < 64;
        boolean narrow = rect.width < 90;
        int textX = rect.x + (tiny ? 5 : 8);
        g.clipRect(textX - 1, rect.y + 2, rect.x + rect.width - textX - 1, rect.height - 4);
        int textWidth = rect.x + rect.width - textX - 3;
        String sections = members.size() > 1
                ? members.size() + " sections (combined)" : s.sectionName();
        String[] lines;
        if (baseSection != null && !isBusy) {
            // Section view: code, part (+ group), teacher. The time is on the axis.
            String group = s.sectionName().regionMatches(true, 0, baseSection, 0,
                    baseSection.length()) ? s.sectionName().substring(
                    baseSection.length()).trim() : s.sectionName();
            String part = UIUtils.sessionLabel(s.sessionType())
                    + (group.isEmpty() ? "" : " · " + group)
                    + (members.size() > 1 ? " · combined" : "");
            lines = new String[] {slot.courseCode(), part, s.teacherName()};
        } else {
            String who = isBusy ? "Busy · " + slot.intakeName() + " " + sections
                    : label == Label.SECTION ? s.teacherName() : slot.intakeName() + " · "
                    + sections;
            lines = new String[] {
                    slot.courseCode() + (narrow ? "" : " · " + UIUtils.sessionLabel(
                            s.sessionType())),
                    who,
                    UIUtils.timeRange(s.startTime(), s.endTime()),
            };
        }
        Font[] fonts = {
                UIUtils.font(tiny ? 10 : narrow ? 11 : 12, Font.BOLD),
                UIUtils.font(tiny ? 9 : narrow ? 10 : 11, Font.PLAIN),
                UIUtils.font(10, Font.PLAIN),
        };
        int y = rect.y + 3;
        for (int i = 0; i < lines.length; i++) {
            FontMetrics metrics = g.getFontMetrics(fonts[i]);
            if (y + metrics.getHeight() > rect.y + rect.height - 1 && i > 0) {
                break;
            }
            g.setFont(fonts[i]);
            g.setColor(isBusy ? UIUtils.MUTED : dimmed ? UIUtils.alpha(UIUtils.TEXT, i == 0
                    ? 190 : 130) : i == 0 ? UIUtils.TEXT : UIUtils.alpha(UIUtils.TEXT, 215));
            g.drawString(UIUtils.ellipsize(lines[i], metrics, textWidth), textX,
                    y + metrics.getAscent());
            y += metrics.getHeight();
        }
        g.setClip(clip);
    }

    // A legend row matching the optimizer's legend.
    public static JComponent legend(boolean withBusy, boolean withFree, boolean withProposal) {
        return legend(withBusy, withFree ? "Available" : null, withProposal);
    }

    public static JComponent legend(boolean withBusy, String freeText, boolean withProposal) {
        javax.swing.JPanel legend = AdminUI.transparent(
                new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 6));
        legend.add(item(UIUtils.THEORY, "Theory"));
        legend.add(item(UIUtils.LAB, "Lab"));
        legend.add(item(UIUtils.CLASH, "Clash"));
        if (withBusy) {
            legend.add(item(UIUtils.SURFACE_LIGHT, "Occupied elsewhere"));
        }
        if (freeText != null) {
            legend.add(item(UIUtils.blend(UIUtils.OFFERED, UIUtils.SURFACE, 0.45), freeText));
        }
        if (withProposal) {
            legend.add(item(UIUtils.SUCCESS, "Proposed class"));
        }
        return legend;
    }

    // Legend of the focused section view (Timetable Slots).
    public static JComponent focusLegend() {
        javax.swing.JPanel legend = AdminUI.transparent(
                new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 6));
        legend.add(item(UIUtils.THEORY, "Theory"));
        legend.add(item(UIUtils.LAB, "Lab"));
        legend.add(swatch(new Swatch() {
            @Override
            public void paint(Graphics2D g, Rectangle r) {
                g.setColor(UIUtils.blend(UIUtils.THEORY, UIUtils.SURFACE, 0.22));
                g.fillRoundRect(r.x, r.y, r.width, r.height, 4, 4);
                g.setColor(UIUtils.alpha(UIUtils.THEORY, 150));
                g.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 4, 4);
            }
        }, "Other courses of the section"));
        legend.add(swatch(new Swatch() {
            @Override
            public void paint(Graphics2D g, Rectangle r) {
                paintBusyBand(g, r);
            }
        }, "Teacher busy elsewhere"));
        legend.add(item(UIUtils.SUCCESS, "Proposed class"));
        return legend;
    }

    private interface Swatch {
        void paint(Graphics2D g, Rectangle r);
    }

    private static JComponent swatch(Swatch swatch, String text) {
        javax.swing.JLabel label = new javax.swing.JLabel(text) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                swatch.paint(g, new Rectangle(0, (getHeight() - 12) / 2, 12, 12));
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        label.setFont(UIUtils.font(12, Font.PLAIN));
        label.setForeground(UIUtils.MUTED);
        label.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 18, 0, 14));
        return label;
    }

    private static JComponent item(Color color, String text) {
        javax.swing.JLabel label = new javax.swing.JLabel(text) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(0, (getHeight() - 12) / 2, 12, 12, 4, 4);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        label.setFont(UIUtils.font(12, Font.PLAIN));
        label.setForeground(UIUtils.MUTED);
        label.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 18, 0, 14));
        return label;
    }
}
