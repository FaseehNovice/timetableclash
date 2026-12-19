package service.admin;

import database.IntakeDAO;
import database.LabTheoryDAO;
import database.TimetableSlotDAO;
import datastructures.ArrayList;
import datastructures.HashMap;
import model.AdminSlot;
import model.ClassPeriods;
import model.PartChange;
import model.Teacher;
import model.TeachingDay;
import model.TimetableSlot;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.Comparator;

// Puts the whole timetable on the class periods, once:
//   1. every lab/theory part gets a length of whole periods (60 -> 90,
//      120 -> 180 minutes);
//   2. every class that does not fill whole periods from a period start is
//      moved to a period: the nearest one on the same day where neither its
//      section(s) nor its teacher has a class, else the nearest such period
//      on the closest other day. A combined class (one teacher, one part,
//      several sections at one time) moves as one.
// Classes already on the periods stay where they are. If a class fits
// nowhere without a clash it is put at its nearest period and reported.
//
// preview() only reads; apply() does the same plan and writes it in one
// transaction, after locking every intake.
public final class PeriodFitService {
    public record Plan(ArrayList<PartChange> parts, int classes, int classesMoved,
                       ArrayList<String> moves, ArrayList<String> clashes) {
        public boolean nothingToDo() {
            return parts.isEmpty() && classesMoved == 0;
        }
    }

    // One class, or one combined class (several sections at once).
    private static final class Unit {
        final ArrayList<AdminSlot> members = new ArrayList<>();
        int minutes;
        int day;
        LocalTime start;
        LocalTime end;
        boolean fixed;
    }

    private final TransactionRunner runner;
    private final IntakeDAO intakeDAO = new IntakeDAO();
    private final LabTheoryDAO partDAO = new LabTheoryDAO();
    private final TimetableSlotDAO slotDAO = new TimetableSlotDAO();

    PeriodFitService(TransactionRunner runner) {
        this.runner = runner;
    }

    public Plan preview() throws SQLException, ValidationException {
        return runner.read(new TransactionRunner.Work<Plan>() {
            @Override
            public Plan run(Connection connection) throws SQLException {
                return plan(connection, null);
            }
        });
    }

    public Plan apply() throws SQLException, ValidationException {
        return runner.write(new TransactionRunner.Work<Plan>() {
            @Override
            public Plan run(Connection connection) throws SQLException {
                intakeDAO.lockAll(connection);
                ArrayList<Unit> moved = new ArrayList<>();
                Plan plan = plan(connection, moved);
                for (PartChange part : plan.parts()) {
                    partDAO.setDuration(connection, part.labTheoryId(), part.toMinutes());
                }
                // Park every moving class first, so no move collides with a
                // class that has not moved yet.
                for (Unit unit : moved) {
                    for (AdminSlot slot : unit.members) {
                        slotDAO.park(connection, slot.id());
                    }
                }
                for (Unit unit : moved) {
                    for (AdminSlot slot : unit.members) {
                        slotDAO.setTime(connection, slot.id(), TeachingDay.day(unit.day),
                                unit.start, unit.end);
                    }
                }
                return plan;
            }
        });
    }

    // moved (may be null) receives the units that change time.
    private Plan plan(Connection connection, ArrayList<Unit> moved) throws SQLException {
        ArrayList<PartChange> parts = partDAO.findNotWhole(connection,
                ClassPeriods.LENGTH_MINUTES);
        HashMap<Integer, Integer> newLength = new HashMap<>();
        for (PartChange part : parts) {
            newLength.put(part.labTheoryId(), part.toMinutes());
        }
        ArrayList<AdminSlot> slots = slotDAO.findAll(connection);

        // Group combined classes: same part, teacher, day and times.
        HashMap<String, Unit> byKey = new HashMap<>();
        ArrayList<Unit> units = new ArrayList<>();
        for (AdminSlot slot : slots) {
            TimetableSlot s = slot.slot();
            String key = s.labTheoryId() + "|" + s.teacherId() + "|" + s.dayOfWeek() + "|"
                    + s.startTime() + "|" + s.endTime();
            Unit unit = byKey.get(key);
            if (unit == null) {
                unit = new Unit();
                unit.minutes = newLength.getOrDefault(s.labTheoryId(), s.durationMinutes());
                unit.day = Math.max(0, TeachingDay.indexOf(s.dayOfWeek()));
                unit.start = s.startTime();
                unit.end = s.endTime();
                unit.fixed = ClassPeriods.isStart(s.startTime())
                        && TeachingDay.minutesBetween(s.startTime(), s.endTime()) == unit.minutes
                        && !s.endTime().isAfter(ClassPeriods.DAY_END);
                byKey.put(key, unit);
                units.add(unit);
            }
            unit.members.add(slot);
        }

        // Classes already on the periods keep their place; the others are
        // placed one by one at the free period nearest to their old time.
        ArrayList<Unit> placed = new ArrayList<>();
        ArrayList<Unit> toMove = new ArrayList<>();
        for (Unit unit : units) {
            if (unit.fixed) {
                placed.add(unit);
            } else {
                toMove.add(unit);
            }
        }
        // The hardest classes go first while the week is still open: the
        // longest, then those shared by most sections; then by day and time.
        toMove.sort(new Comparator<Unit>() {
            @Override
            public int compare(Unit a, Unit b) {
                if (a.minutes != b.minutes) {
                    return Integer.compare(b.minutes, a.minutes);
                }
                if (a.members.size() != b.members.size()) {
                    return Integer.compare(b.members.size(), a.members.size());
                }
                if (a.day != b.day) {
                    return Integer.compare(a.day, b.day);
                }
                return a.start.compareTo(b.start);
            }
        });

        ArrayList<String> moves = new ArrayList<>();
        ArrayList<String> clashes = new ArrayList<>();
        int classesMoved = 0;
        for (Unit unit : toMove) {
            String before = dayName(unit.day) + " " + unit.start + "-" + unit.end;
            int[] spot = bestSpot(unit, placed, true);
            boolean clash = spot == null;
            if (clash) {
                spot = bestSpot(unit, placed, false);
            }
            if (spot == null) {
                // Longer than the whole day: cannot happen for valid parts.
                spot = new int[] {unit.day, 0};
            }
            unit.day = spot[0];
            unit.start = ClassPeriods.start(spot[1]);
            unit.end = unit.start.plusMinutes(unit.minutes);
            placed.add(unit);
            classesMoved += unit.members.size();
            if (moved != null) {
                moved.add(unit);
            }
            String text = describe(unit) + ": " + before + " → " + dayName(unit.day) + " "
                    + unit.start + "-" + unit.end;
            moves.add(text);
            if (clash) {
                clashes.add(text);
            }
        }
        return new Plan(parts, slots.size(), classesMoved, moves, clashes);
    }

    // The free {day, period} nearest to the unit's time: the same day first
    // (nearest period first), then the closest other days. With free false,
    // the nearest period on the same day that does not repeat a class of the
    // same part and section at the same start.
    private static int[] bestSpot(Unit unit, ArrayList<Unit> placed, boolean free) {
        int[] order = dayOrder(unit.day);
        for (int day : order) {
            ArrayList<Integer> periods = new ArrayList<>();
            for (int p = 0; p < ClassPeriods.COUNT; p++) {
                if (ClassPeriods.fits(p, unit.minutes)) {
                    periods.add(p);
                }
            }
            periods.sort(new Comparator<Integer>() {
                @Override
                public int compare(Integer a, Integer b) {
                    return Integer.compare(distance(unit.start, a), distance(unit.start, b));
                }
            });
            for (int p : periods) {
                LocalTime start = ClassPeriods.start(p);
                LocalTime end = start.plusMinutes(unit.minutes);
                if (free ? !clashes(unit, day, start, end, placed)
                        : !sameStart(unit, day, start, placed)) {
                    return new int[] {day, p};
                }
            }
            if (!free) {
                break;
            }
        }
        return null;
    }

    private static int distance(LocalTime from, int period) {
        return Math.abs(TeachingDay.minutesBetween(from, ClassPeriods.start(period)));
    }

    // 0, +1, -1, +2, -2... days from the unit's own day.
    private static int[] dayOrder(int day) {
        int count = TeachingDay.dayCount();
        int[] order = new int[count];
        int n = 0;
        order[n++] = day;
        for (int step = 1; n < count; step++) {
            if (day + step < count) {
                order[n++] = day + step;
            }
            if (day - step >= 0 && n < count) {
                order[n++] = day - step;
            }
        }
        return order;
    }

    private static boolean clashes(Unit unit, int day, LocalTime start, LocalTime end,
                                   ArrayList<Unit> placed) {
        for (Unit other : placed) {
            if (other.day != day || !start.isBefore(other.end) || !other.start.isBefore(end)) {
                continue;
            }
            for (AdminSlot a : unit.members) {
                for (AdminSlot b : other.members) {
                    TimetableSlot x = a.slot();
                    TimetableSlot y = b.slot();
                    if (a.intakeId() == b.intakeId()
                            && ConflictRules.shareStudents(x.sectionName(), y.sectionName())) {
                        return true;
                    }
                    if (x.teacherId() == y.teacherId()
                            && !Teacher.isPlaceholder(x.teacherName())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // Would repeat (section, part, day, start), which the database forbids.
    private static boolean sameStart(Unit unit, int day, LocalTime start,
                                     ArrayList<Unit> placed) {
        for (Unit other : placed) {
            if (other.day != day || !other.start.equals(start)) {
                continue;
            }
            for (AdminSlot a : unit.members) {
                for (AdminSlot b : other.members) {
                    if (a.slot().labTheoryId() == b.slot().labTheoryId()
                            && a.slot().sectionName().equalsIgnoreCase(b.slot().sectionName())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static String describe(Unit unit) {
        TimetableSlot s = unit.members.get(0).slot();
        StringBuilder sections = new StringBuilder();
        for (AdminSlot member : unit.members) {
            sections.append(sections.length() == 0 ? "" : ", ").append(member.slot().sectionName());
        }
        return unit.members.get(0).courseCode() + " " + (s.isLab() ? "lab" : "theory") + " ("
                + sections + ")";
    }

    // 0 -> "Monday"
    private static String dayName(int index) {
        String day = TeachingDay.day(index);
        return day.charAt(0) + day.substring(1).toLowerCase();
    }
}
