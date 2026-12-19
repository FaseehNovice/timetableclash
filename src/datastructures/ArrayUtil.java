package datastructures;

// Small array helpers, so the project needs no java.util collection or
// array classes: wiping secrets and sorting ids.
public final class ArrayUtil {
    private ArrayUtil() {
    }

    // Overwrites a password or key so it does not stay in memory.
    public static void wipe(char[] values) {
        if (values == null) {
            return;
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = '\0';
        }
    }

    public static void wipe(byte[] values) {
        if (values == null) {
            return;
        }
        for (int i = 0; i < values.length; i++) {
            values[i] = 0;
        }
    }

    // Insertion sort, ascending. The arrays sorted here are a few ids long.
    public static void sort(int[] values) {
        for (int i = 1; i < values.length; i++) {
            int value = values[i];
            int j = i - 1;
            while (j >= 0 && values[j] > value) {
                values[j + 1] = values[j];
                j--;
            }
            values[j + 1] = value;
        }
    }
}
