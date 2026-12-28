package ui;

import data.TimetableRepository;
import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.Course;
import model.CourseCatalog;
import model.EditSnapshot;
import model.Intake;
import model.OptimizationResult;
import model.PlacementResult;
import model.ScheduleMetrics;
import model.Timetable;
import model.TimetableItem;
import model.TimetableSlot;
import scheduling.ClashAnalyzer;
import service.PlacementService;
import service.TimetableEditHistory;
import service.TimetableService;
import ui.components.NotificationComponent.Kind;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class MainFrame extends JFrame {
    private final TimetableService timetableService;
    private final PlacementService placementService = new PlacementService();
    private final TimetableEditHistory history = new TimetableEditHistory();
    private final CourseSelectionPanel selectionPanel = new CourseSelectionPanel();
    private final TimetablePanel timetablePanel = new TimetablePanel();
    private final AdvisorChatPanel advisorPanel = new AdvisorChatPanel();

    private CourseCatalog catalog;
    private HashSet<Integer> selected = new HashSet<>();
    private Timetable current = Timetable.empty();
    private EditSnapshot optimizedSnapshot;
    private int catalogRequest;
    private int optimizeRequest;
    private boolean freshHistory;

    public MainFrame(TimetableRepository repository) {
        timetableService = new TimetableService(repository);
        setTitle("Fashamizer");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1100, 700));
        getContentPane().setBackground(UIUtils.BACKGROUND);
        setLayout(new BorderLayout());

        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        int leftWidth = Math.max(390, Math.min(520, (int) (screenWidth * 0.27)));
        selectionPanel.setPreferredSize(new Dimension(leftWidth, 600));
        add(selectionPanel, BorderLayout.WEST);
        add(timetablePanel, BorderLayout.CENTER);
        add(advisorPanel, BorderLayout.EAST);

        wire();
        history.reset(new EditSnapshot(current, selected));
        refresh();
        loadIntakes();
    }

    public void showMaximized() {
        setBounds(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds());
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        setVisible(true);
    }

    private void wire() {
        selectionPanel.setIntakeListener(new Consumer<Intake>() {
            @Override
            public void accept(Intake intake) {
                loadCatalog(intake);
            }
        });
        selectionPanel.setSelectionListener(new Consumer<HashSet<Integer>>() {
            @Override
            public void accept(HashSet<Integer> ids) {
                selected = new HashSet<>(ids);
                optimize();
            }
        });
        timetablePanel.grid().setDropHandler(new TimetableGrid.DropHandler() {
            @Override
            public boolean drop(DragPayload payload, TimetableSlot slotAtDropPoint) {
                return handleDrop(payload, slotAtDropPoint);
            }
        });
        timetablePanel.courseList().setRemoveListener(new IntConsumer() {
            @Override
            public void accept(int courseId) {
                removeCourse(courseId);
            }
        });

        ActionListener actions = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runCommand(event.getActionCommand());
            }
        };
        timetablePanel.optimizeButton().setActionCommand("optimize");
        timetablePanel.undoButton().setActionCommand("undo");
        timetablePanel.redoButton().setActionCommand("redo");
        timetablePanel.resetButton().setActionCommand("reset");
        timetablePanel.optimizeButton().addActionListener(actions);
        timetablePanel.undoButton().addActionListener(actions);
        timetablePanel.redoButton().addActionListener(actions);
        timetablePanel.resetButton().addActionListener(actions);
        timetablePanel.advisorButton().addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                advisorPanel.setExpanded(!advisorPanel.isExpanded());
            }
        });
        timetablePanel.adminButton().addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                openAdminPortal();
            }
        });

        JComponent root = getRootPane();
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), "undo");
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK), "redo");
    }

    private void runCommand(String command) {
        if (command.equals("optimize")) {
            optimize();
        } else if (command.equals("undo")) {
            undo();
        } else if (command.equals("redo")) {
            redo();
        } else if (command.equals("reset")) {
            reset();
        }
    }

    private void bind(JComponent component, KeyStroke key, String command) {
        component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, command);
        component.getActionMap().put(command, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runCommand(command);
            }
        });
    }

    private void openAdminPortal() {
        try {
            boolean opened = ui.admin.AdminPortalLauncher.open(new Runnable() {
                @Override
                public void run() {
                    showMessage("Administration portal closed. Timetable data reloaded.",
                            Kind.INFO);
                    loadIntakes();
                }
            });
            if (!opened) {
                showMessage("The administration portal is already open.", Kind.INFO);
            }
        } catch (IllegalStateException ex) {
            showMessage("Cannot open the administration portal: " + ex.getMessage(),
                    Kind.ERROR);
        }
    }

    private void loadIntakes() {
        new SwingWorker<ArrayList<Intake>, Void>() {
            @Override
            protected ArrayList<Intake> doInBackground() throws Exception {
                return timetableService.getIntakes();
            }

            @Override
            protected void done() {
                try {
                    selectionPanel.setIntakes(get());
                } catch (Exception ex) {
                    showMessage("Could not load intakes: " + rootMessage(ex), Kind.ERROR);
                }
            }
        }.execute();
    }

    private void loadCatalog(Intake intake) {
        int request = ++catalogRequest;
        optimizeRequest++;
        catalog = null;
        selected = new HashSet<>();
        current = Timetable.empty();
        optimizedSnapshot = null;
        history.reset(new EditSnapshot(current, selected));
        timetablePanel.notification().clear();
        refresh();
        if (intake == null) {
            return;
        }
        selectionPanel.showLoading("Loading courses for " + intake.name() + "…");
        new SwingWorker<CourseCatalog, Void>() {
            @Override
            protected CourseCatalog doInBackground() throws Exception {
                return timetableService.loadCatalog(intake);
            }

            @Override
            protected void done() {
                if (request != catalogRequest) {
                    return;
                }
                try {
                    catalog = get();
                    selected = new HashSet<>();
                    selectionPanel.setCatalog(catalog, selected);
                    freshHistory = true;
                    optimize();
                } catch (Exception ex) {
                    selectionPanel.showLoading("Could not load courses.");
                    showMessage("Could not load courses: " + rootMessage(ex), Kind.ERROR);
                }
            }
        }.execute();
    }

    private void optimize() {
        if (catalog == null) {
            return;
        }
        int request = ++optimizeRequest;
        CourseCatalog snapshotCatalog = catalog;
        HashSet<Integer> snapshotSelection = new HashSet<>(selected);
        new SwingWorker<OptimizationResult, Void>() {
            @Override
            protected OptimizationResult doInBackground() {
                return timetableService.optimize(snapshotCatalog, snapshotSelection);
            }

            @Override
            protected void done() {
                if (request != optimizeRequest) {
                    return;
                }
                try {
                    OptimizationResult result = get();
                    current = result.timetable();
                    optimizedSnapshot = new EditSnapshot(current, snapshotSelection);
                    if (freshHistory) {
                        history.reset(optimizedSnapshot);
                        freshHistory = false;
                    } else {
                        history.push(optimizedSnapshot);
                    }
                    refresh();
                    if (snapshotSelection.isEmpty()) {
                        showMessage("Select courses on the left to build your timetable", Kind.INFO);
                    } else if (result.clashFree()) {
                        ScheduleMetrics metrics = result.metrics();
                        showMessage("Optimal timetable: " + UIUtils.count(snapshotSelection.size(), "course")
                                + " over " + UIUtils.count(metrics.activeDays(), "day") + ", "
                                + metrics.idleGapMinutes() + " min of gaps, "
                                + UIUtils.formatTime(metrics.earliestStart()) + "–"
                                + UIUtils.formatTime(metrics.latestFinish()),
                                Kind.SUCCESS);
                    } else {
                        showMessage(result.problem(), Kind.ERROR);
                    }
                } catch (Exception ex) {
                    showMessage("Optimization failed: " + rootMessage(ex), Kind.ERROR);
                }
            }
        }.execute();
    }

    private boolean handleDrop(DragPayload payload, TimetableSlot target) {
        if (catalog == null) {
            return false;
        }
        String title = catalog.courseTitle(payload.courseId());
        if (target == null) {
            showMessage(title + " is not offered at that time. Drop it on one of the"
                    + " highlighted slots.", Kind.WARNING);
            return false;
        }
        PlacementResult result;
        if (payload.kind() == DragPayload.Kind.COURSE) {
            result = placementService.placeCourse(current, catalog, target);
        } else {
            TimetableItem source = null;
            for (TimetableItem item : current.items()) {
                if (payload.matches(item)) {
                    source = item;
                    break;
                }
            }
            if (source == null) {
                showMessage("That class is no longer on the timetable.", Kind.WARNING);
                return false;
            }
            result = placementService.moveItem(current, catalog, source, target);
        }
        if (!result.success()) {
            showMessage(result.message(), Kind.WARNING);
            return false;
        }
        current = result.timetable();
        if (result.courseAdded()) {
            selected.add(payload.courseId());
            selectionPanel.setSelectedSilently(selected);
        }
        history.push(new EditSnapshot(current, selected));
        refresh();
        showMessage(result.message(), result.clash() ? Kind.ERROR : Kind.SUCCESS);
        return true;
    }

    private void removeCourse(int courseId) {
        if (catalog == null || !selected.contains(courseId)) {
            return;
        }
        optimizeRequest++;
        ArrayList<TimetableItem> kept = new ArrayList<>();
        for (TimetableItem item : current.items()) {
            if (item.courseId() != courseId) {
                kept.add(item);
            }
        }
        current = new Timetable(kept);
        selected.remove(courseId);
        selectionPanel.setSelectedSilently(selected);
        history.push(new EditSnapshot(current, selected));
        refresh();
        showMessage(catalog.courseTitle(courseId) + " removed from the timetable."
                + " Press Undo (Ctrl+Z) to bring it back.", Kind.INFO);
    }

    private void undo() {
        restore(history.undo(), "Undone.");
    }

    private void redo() {
        restore(history.redo(), "Redone.");
    }

    private void reset() {
        if (optimizedSnapshot == null) {
            return;
        }
        history.push(optimizedSnapshot);
        restore(optimizedSnapshot, "Back to the optimized timetable.");
    }

    private void restore(EditSnapshot snapshot, String message) {
        if (snapshot == null) {
            return;
        }
        optimizeRequest++;
        current = snapshot.timetable();
        selected = snapshot.selection();
        selectionPanel.setSelectedSilently(selected);
        refresh();
        showMessage(message, Kind.INFO);
    }

    private void refresh() {
        ArrayList<TimetableItem> items = current.items();
        HashMap<TimetableItem, ArrayList<TimetableItem>> clashes =
                ClashAnalyzer.findClashes(items);
        timetablePanel.grid().setData(catalog, items, clashes.keys());
        timetablePanel.grid().setEmptyMessage(catalog == null
                ? "Choose a session and intake year to load courses."
                : "Select courses on the left to build your timetable");
        ArrayList<TimetableSlot> options = catalog == null ? new ArrayList<>()
                : placementService.availableOptions(current, catalog, selected);
        timetablePanel.courseList().setData(catalog, current, selected, clashes, options);
        advisorPanel.setContext(catalog, current, selected, clashes);
        if (catalog != null) {
            selectionPanel.setTeachers(teachers(items));
        }

        int credits = 0;
        if (catalog != null) {
            for (Course course : catalog.courses()) {
                if (selected.contains(course.id())) {
                    credits += course.creditHours();
                }
            }
        }
        HashSet<String> days = new HashSet<>();
        for (TimetableItem item : items) {
            days.add(item.slot().dayOfWeek());
        }
        String summary = catalog == null ? " "
                : UIUtils.count(selected.size(), "course") + "  ·  " + UIUtils.count(credits, "credit hour")
                + "  ·  " + UIUtils.count(days.size(), "day") + "  ·  "
                + (clashes.isEmpty() ? "no clashes" : clashes.size() + " clashing");
        timetablePanel.setSummary(summary, !clashes.isEmpty());

        timetablePanel.undoButton().setEnabled(history.canUndo());
        timetablePanel.redoButton().setEnabled(history.canRedo());
        timetablePanel.resetButton().setEnabled(optimizedSnapshot != null);
        timetablePanel.optimizeButton().setEnabled(catalog != null && !selected.isEmpty());
    }

    private HashMap<Integer, String> teachers(ArrayList<TimetableItem> items) {
        HashMap<Integer, String> teachers = new HashMap<>();
        for (Course course : catalog.courses()) {
            String teacher = null;
            for (TimetableItem item : items) {
                if (item.courseId() != course.id()) {
                    continue;
                }
                if (!item.slot().isLab()) {
                    teacher = item.slot().teacherName();
                    break;
                }
                if (teacher == null) {
                    teacher = item.slot().teacherName();
                }
            }
            teachers.put(course.id(), teacher != null ? teacher : catalog.primaryTeacher(course.id()));
        }
        return teachers;
    }

    private void showMessage(String message, Kind kind) {
        timetablePanel.notification().show(message, kind);
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName()
                : cause.getMessage();
    }
}
