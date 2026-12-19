package ui.admin;

import ui.UIUtils;
import ui.components.CustomButton;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;

// Confirmation and message dialogs in the app's style (the standard option
// pane would use the default look-and-feel buttons).
public final class AdminDialogs {
    private AdminDialogs() {
    }

    public static boolean confirm(Window owner, String title, String message, String action,
                                  boolean danger) {
        boolean[] answer = {false};
        JDialog dialog = base(owner, title);
        CustomButton yes = new CustomButton(action, danger ? UIUtils.DANGER : UIUtils.PRIMARY);
        CustomButton no = CustomButton.secondary("Cancel");
        yes.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                answer[0] = true;
                dialog.dispose();
            }
        });
        no.addActionListener(close(dialog));
        layout(dialog, title, message, danger ? UIUtils.DANGER : UIUtils.PRIMARY, yes, no);
        dialog.getRootPane().setDefaultButton(no);
        dialog.setVisible(true);
        return answer[0];
    }

    public static void message(Window owner, String title, String message, boolean error) {
        JDialog dialog = base(owner, title);
        CustomButton ok = new CustomButton("OK");
        ok.addActionListener(close(dialog));
        layout(dialog, title, message, error ? UIUtils.DANGER : UIUtils.PRIMARY, ok);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.setVisible(true);
    }

    static JDialog base(Window owner, String title) {
        JDialog dialog = new JDialog(owner, title, JDialog.DEFAULT_MODALITY_TYPE);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.getContentPane().setBackground(UIUtils.BACKGROUND);
        dialog.getRootPane().registerKeyboardAction(close(dialog),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        return dialog;
    }

    static ActionListener close(JDialog dialog) {
        return new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dialog.dispose();
            }
        };
    }

    static JTextArea text(String message) {
        JTextArea area = new JTextArea(message);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setForeground(UIUtils.TEXT);
        area.setFont(UIUtils.font(13, Font.PLAIN));
        area.setBorder(BorderFactory.createEmptyBorder());
        return area;
    }

    private static void layout(JDialog dialog, String title, String message, Color accent,
                               JComponent... buttons) {
        // The button colour (red for destructive actions) carries the meaning.
        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(UIUtils.BACKGROUND);
        root.setBorder(BorderFactory.createEmptyBorder(20, 22, 16, 22));
        root.add(AdminUI.heading(title), BorderLayout.NORTH);
        JTextArea area = text(message);
        area.setSize(new Dimension(440, Short.MAX_VALUE));
        area.setPreferredSize(new Dimension(440, area.getPreferredSize().height));
        root.add(area, BorderLayout.CENTER);
        root.add(AdminUI.rightRow(buttons), BorderLayout.SOUTH);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(dialog.getOwner());
    }
}
