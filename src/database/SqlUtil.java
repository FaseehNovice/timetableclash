package database;

final class SqlUtil {
    private SqlUtil() {
    }

    static String placeholders(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(i == 0 ? "?" : ",?");
        }
        return text.toString();
    }
}
