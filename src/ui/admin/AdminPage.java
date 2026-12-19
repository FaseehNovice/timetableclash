package ui.admin;

import datastructures.ArrayList;
import service.admin.AdminErrors;
import ui.UIUtils;
import ui.components.NotificationComponent.Kind;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Font;

// One screen of the portal: a header (title, subtitle, actions) above a body,
// laid out like the optimizer's timetable panel. Database work goes through
// run(), which keeps it off the Swing thread, shows the busy indicator and
// disables the screen's action buttons until it finishes, so a click cannot
// be submitted twice.
public abstract class AdminPage extends JPanel {
    protected interface Job<T> {
        T call() throws Exception;
    }

    protected interface Then<T> {
        void accept(T value);
    }

    protected final AdminContext context;
    private final JLabel subtitle = new JLabel(" ");
    private final JPanel actionsPanel = AdminUI.rightRow();
    private final JPanel statusSlot = AdminUI.transparent(new BorderLayout());
    private final ArrayList<JComponent> guarded = new ArrayList<>();
    private int running;

    protected AdminPage(AdminContext context, String title, String subtitleText) {
        super(new BorderLayout(0, 12));
        this.context = context;
        setOpaque(true);
        setBackground(UIUtils.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        // One row: title and summary on the left, the notification bar in the
        // middle, the screen's buttons on the right.
        JPanel titleRow = AdminUI.transparent(new BorderLayout(16, 0));
        JPanel titles = AdminUI.transparent(new BorderLayout(0, 0));
        titles.add(AdminUI.title(title), BorderLayout.WEST);
        subtitle.setText(subtitleText);
        subtitle.setFont(UIUtils.font(13, Font.PLAIN));
        subtitle.setForeground(UIUtils.MUTED);
        subtitle.setBorder(BorderFactory.createEmptyBorder(6, 16, 0, 0));
        titles.add(subtitle, BorderLayout.CENTER);
        titleRow.add(titles, BorderLayout.WEST);
        titleRow.add(statusSlot, BorderLayout.CENTER);
        titleRow.add(actionsPanel, BorderLayout.EAST);
        add(titleRow, BorderLayout.NORTH);
    }

    // The window's notification bar moves into the header of the screen
    // being shown, where the optimizer shows its own notifications.
    void showStatus(JComponent status) {
        statusSlot.add(status, BorderLayout.CENTER);
        statusSlot.revalidate();
    }

    // Called each time the screen is shown.
    public void onShow(Object argument) {
        refresh();
    }

    public abstract void refresh();

    protected void setSubtitle(String text) {
        subtitle.setText(text);
        subtitle.setToolTipText(text);
    }

    protected void addAction(JComponent action) {
        actionsPanel.add(action);
        guard(action);
    }

    // Disabled while this screen's database work runs.
    protected void guard(JComponent component) {
        guarded.add(component);
    }

    protected void setBody(JComponent body) {
        add(body, BorderLayout.CENTER);
    }

    protected boolean isRunning() {
        return running > 0;
    }

    protected <T> void run(String label, Job<T> job, Then<T> then) {
        running++;
        updateGuarded();
        context.busy(true, label);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return job.call();
            }

            @Override
            protected void done() {
                running--;
                context.busy(false, null);
                updateGuarded();
                try {
                    T value = get();
                    if (then != null) {
                        then.accept(value);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    handle(ex);
                }
            }
        }.execute();
    }

    protected void handle(Throwable error) {
        if (AdminErrors.isSessionEnded(error)) {
            context.sessionEnded();
            return;
        }
        context.notify(AdminErrors.describe(error), Kind.ERROR);
    }

    protected void success(String message) {
        context.notify(message, Kind.SUCCESS);
    }

    // Lets subclasses keep buttons disabled that need a selection.
    protected void updateGuarded() {
        boolean idle = running == 0;
        for (JComponent component : guarded) {
            component.setEnabled(idle && enabledWhenIdle(component));
        }
    }

    protected boolean enabledWhenIdle(JComponent component) {
        return true;
    }
}
