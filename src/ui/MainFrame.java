package ui;

import data.TimetableRepository;
import model.AcademicScheme;
import model.Course;
import model.CourseCatalog;
import model.EditSnapshot;
import model.Offering;
import model.OptimizationResult;
import model.PlacementResult;
import model.Timetable;
import model.TimetableItem;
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
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Main window and controller: course selection on the left, timetable and
 * course list on the right. Selecting courses re-optimizes the timetable;
 * drag-and-drop edits it.
 */
public final class MainFrame extends JFrame {
    private final TimetableService timetableService;
    private final PlacementService placementService = new PlacementService();
    private final TimetableEditHistory history = new TimetableEditHistory();
    private final CourseSelectionPanel selectionPanel = new CourseSelectionPanel();
    private final TimetablePanel timetablePanel = new TimetablePanel();

    private CourseCatalog catalog;
    private Set<Long> selected = new LinkedHashSet<>();
    private Timetable current = emptyTimetable();
    private EditSnapshot optimizedSnapshot;
    private int catalogRequest;
    private int optimizeRequest;
    private boolean freshHistory;

    public MainFrame(TimetableRepository repository) {
        super("COMSATS Timetable Optimizer");
        timetableService = new TimetableService(repository);
        setTitle("COMSATS Timetable Optimizer  ·  " + timetableService.sourceName());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1100, 700));
        getContentPane().setBackground(UIUtils.BACKGROUND);
        setLayout(new BorderLayout());

        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        int leftWidth = Math.max(390, Math.min(520, (int) (screenWidth * 0.27)));
        selectionPanel.setPreferredSize(new Dimension(leftWidth, 600));
        add(selectionPanel, BorderLayout.WEST);
        add(timetablePanel, BorderLayout.CENTER);

        wire();
        history.reset(new EditSnapshot(current, selected));
        refresh();
        loadSchemes();
    }

    /** Opens the window maximized to fill the whole screen. */
    public void showMaximized() {
        setBounds(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds());
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        setVisible(true);
    }

    private void wire() {
        selectionPanel.setSchemeListener(this::loadCatalog);
        selectionPanel.setSelectionListener(ids -> {
            selected = new LinkedHashSet<>(ids);
            optimize();
        });
        timetablePanel.grid().setDropHandler(this::handleDrop);
        timetablePanel.courseList().setRemoveListener(this::removeCourse);
        timetablePanel.optimizeButton().addActionListener(event -> optimize());
        timetablePanel.undoButton().addActionListener(event -> undo());
        timetablePanel.redoButton().addActionListener(event -> redo());
        timetablePanel.resetButton().addActionListener(event -> reset());

        JComponent root = getRootPane();
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK),
                "undo", this::undo);
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK),
                "redo", this::redo);
    }

    private static void bind(JComponent component, KeyStroke key, String name, Runnable action) {
        component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    // ---------------------------------------------------------------- loading

    private void loadSchemes() {
        new SwingWorker<List<AcademicScheme>, Void>() {
            @Override
            protected List<AcademicScheme> doInBackground() throws Exception {
                return timetableService.getAllSchemes();
            }

            @Override
            protected void done() {
                try {
                    selectionPanel.setSchemes(get());
                } catch (Exception ex) {
                    showMessage("Could not load intakes: " + rootMessage(ex), Kind.ERROR);
                }
            }
        }.execute();
    }

    private void loadCatalog(AcademicScheme scheme) {
        int request = ++catalogRequest;
        optimizeRequest++;
        catalog = null;
        selected = new LinkedHashSet<>();
        current = emptyTimetable();
        optimizedSnapshot = null;
        history.reset(new EditSnapshot(current, selected));
        timetablePanel.notification().clear();
        refresh();
        if (scheme == null) {
            return;
        }
        selectionPanel.showLoading("Loading courses for " + scheme.admissionBatch() + "…");
        new SwingWorker<CourseCatalog, Void>() {
            @Override
            protected CourseCatalog doInBackground() throws Exception {
                return timetableService.loadCatalog(scheme);
            }

            @Override
            protected void done() {
                if (request != catalogRequest) {
                    return;
                }
                try {
                    catalog = get();
                    selected = catalog.courses().stream()
                            .filter(Course::compulsory)
                            .map(Course::id)
                            .collect(Collectors.toCollection(LinkedHashSet::new));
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

    // ---------------------------------------------------------------- optimize

    private void optimize() {
        if (catalog == null) {
            return;
        }
        int request = ++optimizeRequest;
        CourseCatalog snapshotCatalog = catalog;
        Set<Long> snapshotSelection = new LinkedHashSet<>(selected);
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
                    current = result.candidates().get(0).timetable().copy();
                    optimizedSnapshot = new EditSnapshot(current, snapshotSelection);
                    if (freshHistory) {
                        history.reset(optimizedSnapshot);
                        freshHistory = false;
                    } else {
                        history.push(optimizedSnapshot);
                    }
                    refresh();
                    if (snapshotSelection.isEmpty()) {
                        showMessage("Select courses on the left to build your timetable.", Kind.INFO);
                    } else if (result.clashFree()) {
                        var metrics = result.candidates().get(0).metrics();
                        showMessage("Optimal timetable: " + snapshotSelection.size()
                                + " course(s) over " + metrics.activeDays() + " day(s), "
                                + metrics.idleGapMinutes() + " min of gaps, "
                                + UIUtils.formatTime(metrics.earliestStart()) + "–"
                                + UIUtils.formatTime(metrics.latestFinish()) + ".",
                                Kind.SUCCESS);
                    } else {
                        showMessage(String.join(" ", result.diagnostics()), Kind.ERROR);
                    }
                } catch (Exception ex) {
                    showMessage("Optimization failed: " + rootMessage(ex), Kind.ERROR);
                }
            }
        }.execute();
    }

    // ---------------------------------------------------------------- drag & drop

    private boolean handleDrop(DragPayload payload, Offering target) {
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
            TimetableItem source = current.items().stream()
                    .filter(payload::matches)
                    .findFirst()
                    .orElse(null);
            if (source == null) {
                showMessage("That session is no longer on the timetable.", Kind.WARNING);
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

    /**
     * Deselects a course from the course list's delete icon: its sessions leave
     * the timetable and the rest of the timetable (including manual moves) is kept.
     */
    private void removeCourse(long courseId) {
        if (catalog == null || !selected.contains(courseId)) {
            return;
        }
        optimizeRequest++;
        current = new Timetable(current.optimizationScore(), current.items().stream()
                .filter(item -> item.courseId() != courseId)
                .toList());
        selected.remove(courseId);
        selectionPanel.setSelectedSilently(selected);
        history.push(new EditSnapshot(current, selected));
        refresh();
        showMessage(catalog.courseTitle(courseId) + " removed from the timetable."
                + " Press Undo (Ctrl+Z) to bring it back.", Kind.INFO);
    }

    // ---------------------------------------------------------------- history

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
        EditSnapshot snapshot = optimizedSnapshot.copy();
        history.push(snapshot);
        restore(snapshot, "Back to the optimized timetable.");
    }

    private void restore(EditSnapshot snapshot, String message) {
        if (snapshot == null) {
            return;
        }
        optimizeRequest++;
        current = snapshot.timetable().copy();
        selected = snapshot.mutableSelection();
        selectionPanel.setSelectedSilently(selected);
        refresh();
        showMessage(message, Kind.INFO);
    }

    // ---------------------------------------------------------------- view update

    private void refresh() {
        List<TimetableItem> items = current.items();
        Map<TimetableItem, List<TimetableItem>> clashes = ClashAnalyzer.findClashes(items);
        timetablePanel.grid().setData(catalog, items, clashes.keySet());
        timetablePanel.grid().setEmptyMessage(catalog == null
                ? "Choose a session and intake year to load courses."
                : "Select courses on the left to build your timetable.");
        List<Offering> options = catalog == null ? List.of()
                : placementService.availableOptions(current, catalog, selected);
        timetablePanel.courseList().setData(catalog, current, selected, clashes, options);
        if (catalog != null) {
            selectionPanel.setProfessors(professors(items));
        }

        int credits = catalog == null ? 0 : catalog.courses().stream()
                .filter(course -> selected.contains(course.id()))
                .mapToInt(Course::creditHours)
                .sum();
        long days = items.stream().map(item -> item.offering().dayOfWeek()).distinct().count();
        String summary = catalog == null ? " "
                : selected.size() + " course(s)  ·  " + credits + " credit hours  ·  "
                + items.size() + " sessions  ·  " + days + " day(s)  ·  "
                + (clashes.isEmpty() ? "no clashes" : clashes.size() + " clashing session(s)");
        timetablePanel.setSummary(summary, !clashes.isEmpty());

        timetablePanel.undoButton().setEnabled(history.canUndo());
        timetablePanel.redoButton().setEnabled(history.canRedo());
        timetablePanel.resetButton().setEnabled(optimizedSnapshot != null);
        timetablePanel.optimizeButton().setEnabled(catalog != null && !selected.isEmpty());
    }

    /** Professor shown on each card: the one teaching the placed theory session, if any. */
    private Map<Long, String> professors(List<TimetableItem> items) {
        Map<Long, String> professors = new LinkedHashMap<>();
        for (Course course : catalog.courses()) {
            String professor = items.stream()
                    .filter(item -> item.courseId() == course.id())
                    .sorted((left, right) -> Boolean.compare(
                            "LAB".equalsIgnoreCase(left.offering().sessionType()),
                            "LAB".equalsIgnoreCase(right.offering().sessionType())))
                    .map(item -> item.offering().teacherName())
                    .findFirst()
                    .orElse(catalog.primaryProfessor(course.id()));
            professors.put(course.id(), professor);
        }
        return professors;
    }

    private void showMessage(String message, Kind kind) {
        timetablePanel.notification().show(message, kind);
    }

    private static Timetable emptyTimetable() {
        return new Timetable(0, List.of());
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
