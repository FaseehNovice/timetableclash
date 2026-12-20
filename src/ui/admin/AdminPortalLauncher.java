package ui.admin;

import database.DatabaseConfig;
import database.DatabaseConnection;
import service.admin.AdminAuthService;

import java.awt.Frame;
import java.awt.Window;
import java.sql.DriverManager;

public final class AdminPortalLauncher {
    private static boolean open;

    private AdminPortalLauncher() {
    }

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
