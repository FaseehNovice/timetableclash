package ui.admin;

import service.admin.AdminErrors;
import ui.UIUtils;
import ui.components.CustomButton;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// A modal form: labelled fields, an inline error area and Save/Cancel. The
// save runs in the background; the Save button stays disabled until it
// finishes, so a form cannot be submitted twice. Rule violations appear in
// the form and leave it open for correction.
public final class FormDialog {
    public interface Submit {
        // Does the change; returns the success message.
        String run() throws Exception;
    }

    private final AdminContext context;
    private final JDialog dialog;
    private final JPanel fields = AdminUI.transparent(new GridBagLayout());
    private final JTextArea error = AdminDialogs.text("");
    private final CustomButton save;
    private final CustomButton cancel = CustomButton.secondary("Cancel");
    private Submit submit;
    private int row;
    private boolean saved;
    private String resultMessage;

    public FormDialog(AdminContext context, String title, String saveText) {
        this.context = context;
        dialog = AdminDialogs.base(context.window(), title);
        save = new CustomButton(saveText);
        error.setForeground(new java.awt.Color(252, 165, 165));
        error.setVisible(false);

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(UIUtils.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(20, 22, 16, 22));
        root.add(AdminUI.heading(title), BorderLayout.NORTH);
        JPanel center = AdminUI.transparent(new BorderLayout(0, 12));
        center.add(fields, BorderLayout.CENTER);
        center.add(error, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);
        root.add(AdminUI.rightRow(cancel, save), BorderLayout.SOUTH);
        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(save);

        cancel.addActionListener(AdminDialogs.close(dialog));
        save.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                submit();
            }
        });
    }

    public void addField(String label, JComponent component) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 10, 14);
        fields.add(AdminUI.caption(label), c);
        c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = row++;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 10, 0);
        if (component.getPreferredSize().height < 32) {
            component.setPreferredSize(new Dimension(Math.max(320,
                    component.getPreferredSize().width), 32));
        }
        fields.add(component, c);
    }

    // A full-width component under the fields (a hint, a grid, a table).
    public void addWide(JComponent component) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 2;
        c.weightx = 1;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        c.insets = new Insets(4, 0, 10, 0);
        fields.add(component, c);
    }

    public void onSubmit(Submit action) {
        submit = action;
    }

    public void showError(String message) {
        error.setText(message);
        error.setVisible(message != null && !message.isEmpty());
        dialog.pack();
    }

    public JDialog dialog() {
        return dialog;
    }

    // Shows the form; true when the change was saved.
    public boolean open() {
        dialog.pack();
        dialog.setMinimumSize(new Dimension(520, dialog.getHeight()));
        dialog.setLocationRelativeTo(dialog.getOwner());
        dialog.setVisible(true);
        return saved;
    }

    public String resultMessage() {
        return resultMessage;
    }

    private void submit() {
        if (submit == null || !save.isEnabled()) {
            return;
        }
        save.setEnabled(false);
        cancel.setEnabled(false);
        showError("");
        context.busy(true, "Saving…");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return submit.run();
            }

            @Override
            protected void done() {
                context.busy(false, null);
                save.setEnabled(true);
                cancel.setEnabled(true);
                try {
                    resultMessage = get();
                    saved = true;
                    dialog.dispose();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (AdminErrors.isSessionEnded(cause)) {
                        dialog.dispose();
                        context.sessionEnded();
                        return;
                    }
                    showError(AdminErrors.describe(cause));
                }
            }
        }.execute();
    }
}
