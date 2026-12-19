package ui.admin;

import database.DatabaseConnection;
import datastructures.ArrayList;
import datastructures.HashMap;
import service.admin.AdminAuthService;
import service.admin.AdminPortal;
import ui.UIUtils;
import ui.components.CustomButton;
import ui.components.NotificationComponent;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

// The portal window: a sidebar styled like the optimizer's course panel, a
// status bar with notifications and the busy indicator, and one screen at a
// time. It can only be built from a portal with an active session.
public final class AdminFrame extends JFrame implements AdminContext {
    private final AdminPortal portal;
    private final DatabaseConnection database;
    private final AdminAuthService auth;
    private final Runnable onClose;
    private final NotificationComponent notification = new NotificationComponent();
    private final BusyIndicator busy = new BusyIndicator();
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    private final HashMap<String, AdminPage> pageByKey = new HashMap<>();
    private final ArrayList<NavItem> navItems = new ArrayList<>();
    private final JPanel status = AdminUI.transparent(new BorderLayout(14, 0));
    private boolean closing;

    // Needs a signed-in portal; onClose hands control back to the optimizer
    // (see AdminLoginFrame).
    public AdminFrame(AdminPortal portal, DatabaseConnection database, AdminAuthService auth,
                      Runnable onClose) {
        portal.session().requireActive();
        if (onClose == null) {
            throw new IllegalArgumentException("The portal must be opened from the optimizer.");
        }
        this.onClose = onClose;
        this.portal = portal;
        this.database = database;
        this.auth = auth;
        setTitle("COMSATS Timetable Optimizer  ·  Administration");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 720));
        getContentPane().setBackground(UIUtils.BACKGROUND);
        setLayout(new BorderLayout());

        pages.setOpaque(false);
        JPanel sidebar = buildSidebar();
        add(sidebar, BorderLayout.WEST);

        status.add(notification, BorderLayout.CENTER);
        status.add(busy, BorderLayout.EAST);
        add(pages, BorderLayout.CENTER);

        addPage("dashboard", "Dashboard", new DashboardPage(this));
        addPage("teachers", "Teachers", new TeachersPage(this));
        addPage("courses", "Courses", new CoursesPage(this));
        addPage("programs", "Programs & Intakes", new ProgramsPage(this));
        addPage("sections", "Sections", new SectionsPage(this));
        addPage("curriculum", "Curriculum", new CurriculumPage(this));
        addPage("offerings", "Offerings & Teachers", new OfferingsPage(this));
        addPage("slots", "Timetable Slots", new SlotsPage(this));
        addPage("teacher-timetable", "Teacher Timetable", new TeacherTimetablePage(this));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (AdminDialogs.confirm(AdminFrame.this, "Close the portal",
                        "Sign out and close the administration portal?", "Sign out & close",
                        false)) {
                    closing = true;
                    auth.logout(portal.session());
                    dispose();
                    onClose.run();
                }
            }
        });
        showPage("dashboard", null);
    }

    public void showMaximized() {
        setBounds(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds());
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        setVisible(true);
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 12));
        sidebar.setBackground(UIUtils.BACKGROUND);
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, UIUtils.SURFACE_LIGHT),
                BorderFactory.createEmptyBorder(18, 16, 16, 16)));
        sidebar.setPreferredSize(new Dimension(220, 600));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel title = AdminUI.title("Administration");
        title.setAlignmentX(LEFT_ALIGNMENT);
        top.add(title);
        JLabel who = AdminUI.muted("Signed in as " + portal.session().username());
        who.setAlignmentX(LEFT_ALIGNMENT);
        who.setBorder(BorderFactory.createEmptyBorder(4, 0, 18, 0));
        top.add(who);
        JPanel nav = new JPanel();
        nav.setOpaque(false);
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));
        nav.setAlignmentX(LEFT_ALIGNMENT);
        top.add(nav);
        sidebar.add(top, BorderLayout.NORTH);

        CustomButton logout = CustomButton.secondary("Log out");
        logout.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (AdminDialogs.confirm(AdminFrame.this, "Log out",
                        "End this administrator session? You will need to sign in again.",
                        "Log out", false)) {
                    logout(null);
                }
            }
        });
        JPanel bottom = AdminUI.transparent(new BorderLayout(0, 8));
        bottom.add(AdminUI.muted("Changes apply to the optimizer immediately."),
                BorderLayout.NORTH);
        bottom.add(logout, BorderLayout.SOUTH);
        sidebar.add(bottom, BorderLayout.SOUTH);
        this.navPanel = nav;
        return sidebar;
    }

    private JPanel navPanel;

    private void addPage(String key, String label, AdminPage page) {
        pageByKey.put(key, page);
        pages.add(page, key);
        NavItem item = new NavItem(key, label);
        navItems.add(item);
        navPanel.add(item);
        navPanel.add(Box.createVerticalStrut(2));
    }

    private void logout(String message) {
        if (closing) {
            return;
        }
        closing = true;
        auth.logout(portal.session());
        dispose();
        AdminLoginFrame login = new AdminLoginFrame(database, auth, onClose);
        login.setVisible(true);
        if (message != null) {
            AdminDialogs.message(login, "Signed out", message, false);
        }
    }

    // ----- AdminContext -----

    @Override
    public AdminPortal portal() {
        return portal;
    }

    @Override
    public void notify(String message, NotificationComponent.Kind kind) {
        notification.show(message.replace('\n', ' '), kind);
        if (kind == NotificationComponent.Kind.ERROR && message.indexOf('\n') >= 0) {
            AdminDialogs.message(this, "Not saved", message, true);
        }
    }

    @Override
    public void busy(boolean on, String label) {
        if (on) {
            busy.start(label);
        } else {
            busy.stop();
        }
    }

    @Override
    public void sessionEnded() {
        logout("Your administrator session has ended. Please sign in again.");
    }

    @Override
    public void showPage(String key, Object argument) {
        if (!portal.session().isActive()) {
            sessionEnded();
            return;
        }
        AdminPage page = pageByKey.get(key);
        if (page == null) {
            return;
        }
        for (NavItem item : navItems) {
            item.setSelected(item.key.equals(key));
        }
        page.showStatus(status);
        cards.show(pages, key);
        page.onShow(argument);
    }

    @Override
    public Window window() {
        return this;
    }

    // A sidebar entry, painted like the optimizer's course cards.
    private final class NavItem extends JComponent {
        private final String key;
        private final String label;
        private boolean selected;
        private boolean hover;

        private NavItem(String key, String label) {
            this.key = key;
            this.label = label;
            setOpaque(false);
            setFont(UIUtils.font(13, Font.BOLD));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setAlignmentX(LEFT_ALIGNMENT);
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent event) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent event) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent event) {
                    showPage(key, null);
                }
            };
            addMouseListener(mouse);
        }

        private void setSelected(boolean value) {
            selected = value;
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(190, 32);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, 32);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            // Plain list entry: the current screen sits on the surface colour,
            // like a selected row; no borders or accent bars.
            if (selected || hover) {
                g.setColor(selected ? UIUtils.SURFACE_LIGHT : UIUtils.SURFACE);
                g.fillRoundRect(0, 0, w, h, 8, 8);
            }
            g.setFont(UIUtils.font(13, selected ? Font.BOLD : Font.PLAIN));
            g.setColor(selected || hover ? UIUtils.TEXT : UIUtils.MUTED);
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(label, 14, (h - metrics.getHeight()) / 2 + metrics.getAscent());
            g.dispose();
        }
    }
}
