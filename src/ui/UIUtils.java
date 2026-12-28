package ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class UIUtils {
    // Graphite ramp: the chrome stays neutral so the timetable blocks carry the color.
    public static final Color BACKGROUND = new Color(0x141415);
    public static final Color SURFACE = new Color(0x19191B);
    public static final Color SURFACE_LIGHT = new Color(0x232325);
    public static final Color BORDER = new Color(0x34343A);
    public static final Color PRIMARY = new Color(0x3867C9);
    public static final Color ACCENT = new Color(0x8DB0F2);
    public static final Color TEXT = new Color(0xEDEDED);
    public static final Color MUTED = new Color(0xA1A1A6);
    public static final Color SUCCESS = new Color(0x4CC38A);
    public static final Color WARNING = new Color(0xD9A441);
    public static final Color DANGER = new Color(0xC4373C);
    public static final Color ERROR_TEXT = new Color(0xFF9592);
    public static final Color THEORY = new Color(0x2D4F86);
    public static final Color LAB = new Color(0x2B645E);
    public static final Color CLASH = new Color(0xB8383D);
    public static final Color CLASH_ROW = new Color(0x3A1C1E);
    public static final Color OFFERED = new Color(0x5FB3A9);

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm");

    private UIUtils() {
    }

    // Bold becomes Semibold and italic is dropped, so hierarchy comes from size and color.
    public static Font font(int size, int style) {
        return (style & Font.BOLD) != 0
                ? new Font("Segoe UI Semibold", Font.PLAIN, size)
                : new Font("Segoe UI", Font.PLAIN, size);
    }

    // Times and credit hours, set like a printed schedule.
    public static Font mono(int size) {
        return new Font("Consolas", Font.PLAIN, size);
    }

    // "1 course", "3 classes": no more "course(s)".
    public static String count(int n, String noun) {
        return n + " " + (n == 1 ? noun : noun + (noun.endsWith("s") ? "es" : "s"));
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
