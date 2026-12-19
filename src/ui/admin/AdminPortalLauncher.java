package ui.admin;

import database.DatabaseConfig;
import database.DatabaseConnection;
import service.admin.AdminAuthService;

import java.awt.Frame;
import java.awt.Window;
import java.sql.DriverManager;

// Opens the Administration Portal's login window from inside the optimizer.
// The administrator still signs in with the .env credentials; nothing is
// shared with the optimizer except the database login. Only one portal is
// open at a time; closing it signs out and calls back the optimizer so it
// can reload what the administrator changed.
public final class AdminPortalLauncher {
    private static boolean open;

    private AdminPortalLauncher() {
    }

    // Returns false (and does nothing) when a portal is already open; that
    // window is brought to the front instead.
    public static boolean open(Runnable onClosed) {
        if (open) {
            for (Window window : Window.getWindows()) {
                if (window.isShowing() && (window instanceof AdminLoginFrame
                        || window instanceof AdminFrame)) {
                    if (window instanceof Frame frame && frame.getState() == Frame.ICONIFIED) {
                        frame.setState(Frame.NORMAL);
                    }
                    window.toFront();
                    window.requestFocus();
                }
            }
            return false;
        }
        DatabaseConnection database = new DatabaseConnection(DatabaseConfig.load());
        AdminTheme.apply();
        DriverManager.setLoginTimeout(8);
        open = true;
        new AdminLoginFrame(database, new AdminAuthService(), new Runnable() {
            @Override
            public void run() {
                open = false;
                if (onClosed != null) {
                    onClosed.run();
                }
            }
        }).setVisible(true);
        return true;
    }
}
