package ui.admin;

import ui.Theme;
import ui.UIUtils;

import javax.swing.BorderFactory;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.ColorUIResource;
import java.awt.Color;
import java.awt.Font;

// The optimizer's theme (ui.Theme) plus the few Swing widgets only the
// portal uses: password fields, text areas, check boxes and dialogs.
public final class AdminTheme {
    private AdminTheme() {
    }

    public static void apply() {
        Theme.apply();
        Border fieldBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UIUtils.BORDER, 1, true),
                BorderFactory.createEmptyBorder(5, 8, 5, 8));
        put("PasswordField.background", UIUtils.SURFACE);
        put("PasswordField.foreground", UIUtils.TEXT);
        put("PasswordField.caretForeground", UIUtils.TEXT);
        put("PasswordField.selectionBackground", UIUtils.PRIMARY);
        put("PasswordField.selectionForeground", UIUtils.TEXT);
        UIManager.put("PasswordField.border", fieldBorder);
        UIManager.put("PasswordField.font", UIUtils.font(13, Font.PLAIN));
        put("TextField.disabledBackground", UIUtils.BACKGROUND);
        put("TextArea.background", UIUtils.SURFACE);
        put("TextArea.foreground", UIUtils.TEXT);
        UIManager.put("TextArea.font", UIUtils.font(13, Font.PLAIN));
        put("CheckBox.background", UIUtils.BACKGROUND);
        put("CheckBox.foreground", UIUtils.TEXT);
        UIManager.put("CheckBox.font", UIUtils.font(13, Font.PLAIN));
        put("ComboBox.disabledBackground", UIUtils.BACKGROUND);
        put("ComboBox.disabledForeground", UIUtils.MUTED);
        put("Table.focusCellBackground", UIUtils.SURFACE_LIGHT);
        UIManager.put("Table.focusCellHighlightBorder", BorderFactory.createEmptyBorder());
    }

    private static void put(String key, Color color) {
        UIManager.put(key, new ColorUIResource(color));
    }
}
