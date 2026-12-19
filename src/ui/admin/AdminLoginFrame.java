package ui.admin;

import datastructures.ArrayUtil;
import config.AdminCredentials;
import config.ConfigurationException;
import database.DatabaseConnection;
import service.admin.AdminAuthService;
import service.admin.AdminErrors;
import service.admin.AdminPortal;
import service.admin.AdminSession;
import service.admin.ValidationException;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.RoundedPanel;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

// The administrator login. Credentials come from .env (see AdminCredentials);
// the password is read from the field as a char array and wiped after the
// check. The dashboard opens only with the session a correct login returns.
public final class AdminLoginFrame extends JFrame {
    private final DatabaseConnection database;
    private final AdminAuthService auth;
    private final JTextField username = new JTextField(20);
    private final JPasswordField password = new JPasswordField(20);
    private final CustomButton signIn = new CustomButton("Sign in");
    private final JTextArea message = AdminDialogs.text(" ");
    private final BusyIndicator busy = new BusyIndicator();
    private final Runnable onClose;

    // The portal is only opened from the optimizer (main.Main, its "Admin"
    // button, through AdminPortalLauncher), so this is not public. Closing it
    // only closes the portal's windows and then runs onClose, which hands
    // control back to the optimizer.
    AdminLoginFrame(DatabaseConnection database, AdminAuthService auth, Runnable onClose) {
        if (onClose == null) {
            throw new IllegalArgumentException("The portal must be opened from the optimizer.");
        }
        this.database = database;
        this.auth = auth;
        this.onClose = onClose;
        setTitle("COMSATS Timetable Optimizer  ·  Administration");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                onClose.run();
            }
        });
        getContentPane().setBackground(UIUtils.BACKGROUND);
        setLayout(new GridBagLayout());

        RoundedPanel card = new RoundedPanel(new BorderLayout(), UIUtils.SURFACE, 18);
        card.setBorder(BorderFactory.createEmptyBorder(28, 30, 24, 30));
        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        JLabel title = AdminUI.title("Administration Portal");
        JLabel subtitle = AdminUI.muted("COMSATS Timetable Optimizer · sign in to manage "
                + "timetable data");
        add(content, title, 4);
        add(content, subtitle, 22);
        add(content, AdminUI.caption("Username"), 4);
        add(content, username, 12);
        add(content, AdminUI.caption("Password"), 4);
        add(content, password, 14);
        message.setForeground(new Color(252, 165, 165));
        message.setColumns(30);
        add(content, message, 12);
        JPanel buttons = AdminUI.transparent(new BorderLayout());
        buttons.add(busy, BorderLayout.CENTER);
        buttons.add(signIn, BorderLayout.EAST);
        add(content, buttons, 0);
        card.add(content, BorderLayout.CENTER);
        card.setPreferredSize(new Dimension(430, card.getPreferredSize().height));
        add(card);

        for (JTextField field : new JTextField[] {username, password}) {
            field.setPreferredSize(new Dimension(360, 34));
            field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        }
        ActionListener submit = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                signIn();
            }
        };
        signIn.addActionListener(submit);
        password.addActionListener(submit);
        username.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                password.requestFocusInWindow();
            }
        });
        getRootPane().setDefaultButton(signIn);
        checkConfiguration();

        setMinimumSize(new Dimension(640, 520));
        setSize(900, 640);
        setLocationRelativeTo(null);
    }

    private static void add(JPanel panel, java.awt.Component component, int gapAfter) {
        if (component instanceof javax.swing.JComponent c) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        panel.add(component);
        if (gapAfter > 0) {
            panel.add(Box.createVerticalStrut(gapAfter));
        }
    }

    // Tells the administrator straight away when .env is missing or wrong.
    private void checkConfiguration() {
        try (AdminCredentials ignored = AdminCredentials.load()) {
            showMessage(" ", false);
        } catch (ConfigurationException ex) {
            showMessage("Configuration error: " + ex.getMessage(), true);
        }
    }

    private void showMessage(String text, boolean error) {
        message.setText(text);
        message.setForeground(error ? new Color(252, 165, 165) : UIUtils.MUTED);
        pack();
        setSize(Math.max(getWidth(), 900), Math.max(getHeight(), 640));
    }

    private void signIn() {
        if (!signIn.isEnabled()) {
            return;
        }
        String user = username.getText();
        char[] secret = password.getPassword();
        password.setText("");
        signIn.setEnabled(false);
        busy.start("Signing in…");
        showMessage(" ", false);
        new SwingWorker<AdminPortal, Void>() {
            @Override
            protected AdminPortal doInBackground() throws Exception {
                AdminSession session;
                try {
                    session = auth.login(user, secret);
                } finally {
                    ArrayUtil.wipe(secret);
                }
                AdminPortal portal = new AdminPortal(database, session);
                try {
                    if (!portal.dashboard().schemaReady()) {
                        throw new ValidationException("The database is missing the portal's "
                                + "tables. Create the database with sql/schema.sql, "
                                + "then sign in again.");
                    }
                } catch (Exception ex) {
                    auth.logout(session);
                    throw ex;
                }
                return portal;
            }

            @Override
            protected void done() {
                busy.stop();
                signIn.setEnabled(true);
                try {
                    AdminPortal portal = get();
                    new AdminFrame(portal, database, auth, onClose).showMaximized();
                    dispose();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    boolean config = cause instanceof ConfigurationException;
                    showMessage((config ? "Configuration error: " : "")
                            + AdminErrors.describe(cause), true);
                    password.requestFocusInWindow();
                }
            }
        }.execute();
    }
}
