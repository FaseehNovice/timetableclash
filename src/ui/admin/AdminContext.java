package ui.admin;

import service.admin.AdminPortal;
import ui.components.NotificationComponent;

import java.awt.Window;

public interface AdminContext {
    AdminPortal portal();

    void notify(String message, NotificationComponent.Kind kind);

    void busy(boolean on, String label);

    void sessionEnded();

    void showPage(String key, Object argument);

    Window window();
}
