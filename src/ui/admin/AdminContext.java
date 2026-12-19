package ui.admin;

import service.admin.AdminPortal;
import ui.components.NotificationComponent;

import java.awt.Window;

// What a screen needs from the portal window around it.
public interface AdminContext {
    AdminPortal portal();

    void notify(String message, NotificationComponent.Kind kind);

    void busy(boolean on, String label);

    // The session ended (logout elsewhere): go back to the login screen.
    void sessionEnded();

    // Opens another screen; argument is screen-specific (e.g. a teacher id).
    void showPage(String key, Object argument);

    Window window();
}
