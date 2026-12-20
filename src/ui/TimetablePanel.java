package ui;

import ui.components.CustomButton;
import ui.components.NotificationComponent;
import ui.components.RoundedPanel;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;

public final class TimetablePanel extends JPanel {
    private static final double GRID_SHARE = 0.60;

    private final TimetableGrid grid = new TimetableGrid();
    private final CourseListPanel courseList = new CourseListPanel();
    private final NotificationComponent notification = new NotificationComponent();
    private final JLabel summary = new JLabel(" ");
    private final CustomButton optimizeButton = new CustomButton("Optimize");
    private final CustomButton advisorButton = CustomButton.secondary("Fasha");
    private final CustomButton undoButton = CustomButton.secondary("Undo");
    private final CustomButton redoButton = CustomButton.secondary("Redo");
    private final CustomButton resetButton = CustomButton.secondary("Reset");
    private final CustomButton adminButton = CustomButton.secondary("Admin");

    public TimetablePanel() {
        super(new BorderLayout(0, 10));
        setOpaque(true);
        setBackground(UIUtils.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JPanel header = new JPanel(new BorderLayout(0, 8));
        header.setOpaque(false);

        JPanel titleRow = new JPanel(new BorderLayout(14, 0));
        titleRow.setOpaque(false);
        JPanel titles = new JPanel(new BorderLayout(0, 0));
        titles.setOpaque(false);
        JLabel title = new JLabel("Weekly Timetable");
        title.setFont(UIUtils.font(22, Font.BOLD));
        title.setForeground(UIUtils.TEXT);
        summary.setFont(UIUtils.font(13, Font.PLAIN));
        summary.setForeground(UIUtils.MUTED);
        summary.setBorder(BorderFactory.createEmptyBorder(6, 16, 0, 0));
        titles.add(title, BorderLayout.WEST);
        titles.add(summary, BorderLayout.CENTER);
        titleRow.add(titles, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        optimizeButton.setToolTipText("Re-run the optimizer for the selected courses");
        undoButton.setToolTipText("Undo (Ctrl+Z)");
        redoButton.setToolTipText("Redo (Ctrl+Y)");
        resetButton.setToolTipText("Return to the last optimized timetable");
        actions.add(optimizeButton);
        advisorButton.setToolTipText("Open or close the Fasha chat (course advice)");
        actions.add(advisorButton);
        actions.add(undoButton);
        actions.add(redoButton);
        adminButton.setToolTipText("Sign in to the Administration Portal to manage courses, "
                + "teachers and the timetable");
        actions.add(adminButton);
        actions.add(resetButton);
        titleRow.add(actions, BorderLayout.EAST);
        header.add(titleRow, BorderLayout.NORTH);

        JPanel infoRow = new JPanel(new BorderLayout(16, 0));
        infoRow.setOpaque(false);
        infoRow.add(buildLegend(), BorderLayout.WEST);
        infoRow.add(notification, BorderLayout.CENTER);
        header.add(infoRow, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        JScrollPane gridScroll = new JScrollPane(grid);
        Theme.styleScrollPane(gridScroll);
        RoundedPanel gridCard = new RoundedPanel(new BorderLayout(), UIUtils.SURFACE, 14);
        gridCard.setBorder(BorderFactory.createEmptyBorder(6, 4, 4, 8));
        gridCard.add(gridScroll, BorderLayout.CENTER);

        JPanel body = new JPanel(new SplitLayout(GRID_SHARE, 14));
        body.setOpaque(false);
        body.add(gridCard);
        body.add(courseList);
        add(body, BorderLayout.CENTER);
    }

    public TimetableGrid grid() {
        return grid;
    }

    public CourseListPanel courseList() {
        return courseList;
    }

    public NotificationComponent notification() {
        return notification;
    }

    public CustomButton optimizeButton() {
        return optimizeButton;
    }

    public CustomButton advisorButton() {
        return advisorButton;
    }

    public CustomButton undoButton() {
        return undoButton;
    }

    public CustomButton redoButton() {
        return redoButton;
    }

    public CustomButton adminButton() {
        return adminButton;
    }

    public CustomButton resetButton() {
        return resetButton;
    }

    public void setSummary(String text, boolean hasClashes) {
        summary.setText(text);
        summary.setToolTipText(text.isBlank() ? null : text);
        summary.setForeground(hasClashes ? new Color(252, 165, 165) : UIUtils.MUTED);
    }

    private static JComponent buildLegend() {
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 8));
        legend.setOpaque(false);
        legend.add(legendItem(UIUtils.THEORY, "Theory"));
        legend.add(Box.createHorizontalStrut(14));
        legend.add(legendItem(UIUtils.LAB, "Lab"));
        legend.add(Box.createHorizontalStrut(14));
        legend.add(legendItem(UIUtils.CLASH, "Clash"));
        legend.add(Box.createHorizontalStrut(14));
        legend.add(legendItem(UIUtils.OFFERED, "Offered slot (while dragging)"));
        return legend;
    }

    private static JComponent legendItem(Color color, String text) {
        JLabel label = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(0, (getHeight() - 12) / 2, 12, 12, 4, 4);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        label.setFont(UIUtils.font(12, Font.PLAIN));
        label.setForeground(UIUtils.MUTED);
        label.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
        return label;
    }

    private static final class SplitLayout implements LayoutManager {
        private final double share;
        private final int gap;

        private SplitLayout(double share, int gap) {
            this.share = share;
            this.gap = gap;
        }

        @Override
        public void addLayoutComponent(String name, Component component) {
        }

        @Override
        public void removeLayoutComponent(Component component) {
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            return new Dimension(900, 700);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            return new Dimension(500, 400);
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int width = parent.getWidth() - insets.left - insets.right;
            int height = parent.getHeight() - insets.top - insets.bottom - gap;
            int topHeight = (int) Math.round(height * share);
            if (parent.getComponentCount() > 0) {
                parent.getComponent(0).setBounds(insets.left, insets.top, width, topHeight);
            }
            if (parent.getComponentCount() > 1) {
                parent.getComponent(1).setBounds(insets.left, insets.top + topHeight + gap,
                        width, height - topHeight);
            }
        }
    }
}
