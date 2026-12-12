package ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Colors, fonts and small text helpers shared by the UI. */
public final class UIUtils {
    public static final Color BACKGROUND = new Color(15, 23, 42);
    public static final Color SURFACE = new Color(30, 41, 59);
    public static final Color SURFACE_LIGHT = new Color(51, 65, 85);
    public static final Color BORDER = new Color(71, 85, 105);
    public static final Color PRIMARY = new Color(59, 130, 246);
    public static final Color ACCENT = new Color(56, 189, 248);
    public static final Color TEXT = new Color(248, 250, 252);
    public static final Color MUTED = new Color(148, 163, 184);
    public static final Color SUCCESS = new Color(34, 197, 94);
    public static final Color WARNING = new Color(245, 158, 11);
    public static final Color DANGER = new Color(239, 68, 68);
    public static final Color THEORY = new Color(37, 99, 235);
    public static final Color LAB = new Color(124, 58, 237);
    public static final Color CLASH = new Color(220, 38, 38);
    public static final Color CLASH_ROW = new Color(127, 29, 29);
    public static final Color OFFERED = new Color(20, 184, 166);

    public static final String[] DAYS = model.TeachingDay.DAYS.toArray(String[]::new);

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm");

    private UIUtils() {
    }

    public static Font font(int size, int style) {
        return new Font("Segoe UI", style, size);
    }

    public static String formatTime(LocalTime time) {
        return time == null ? "-" : TIME_FORMAT.format(time);
    }

    public static String timeRange(LocalTime start, LocalTime end) {
        return formatTime(start) + "–" + formatTime(end);
    }

    public static String titleCase(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        String lower = value.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    public static String sessionLabel(String sessionType) {
        return "LAB".equalsIgnoreCase(sessionType) ? "Lab" : "Theory";
    }

    public static int dayIndex(String day) {
        for (int i = 0; i < DAYS.length; i++) {
            if (DAYS[i].equalsIgnoreCase(day)) {
                return i;
            }
        }
        return -1;
    }

    public static Color blend(Color a, Color b, double ratio) {
        double r = Math.max(0, Math.min(1, ratio));
        return new Color(
                (int) Math.round(a.getRed() * r + b.getRed() * (1 - r)),
                (int) Math.round(a.getGreen() * r + b.getGreen() * (1 - r)),
                (int) Math.round(a.getBlue() * r + b.getBlue() * (1 - r)));
    }

    public static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /** Shortens text with an ellipsis so it fits within maxWidth pixels. */
    public static String ellipsize(String text, FontMetrics metrics, int maxWidth) {
        if (text == null || maxWidth <= 0) {
            return "";
        }
        if (metrics.stringWidth(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int available = maxWidth - metrics.stringWidth(ellipsis);
        if (available <= 0) {
            return "";
        }
        int end = text.length();
        while (end > 0 && metrics.stringWidth(text.substring(0, end)) > available) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
    }
}
