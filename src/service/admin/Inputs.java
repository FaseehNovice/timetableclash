package service.admin;

// Checks for form values. Each method returns the cleaned value or throws a
// ValidationException that names the field.
public final class Inputs {
    private Inputs() {
    }

    public static int integer(String text, String field) throws ValidationException {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) {
            throw new ValidationException(field + " is required.");
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw new ValidationException(field + " must be a whole number.");
        }
    }

    public static int range(int value, int min, int max, String field)
            throws ValidationException {
        if (value < min || value > max) {
            throw new ValidationException(field + " must be between " + min + " and " + max + ".");
        }
        return value;
    }

    public static int positiveId(int value, String field) throws ValidationException {
        if (value <= 0) {
            throw new ValidationException(field + " must be a positive number.");
        }
        return value;
    }

    public static String text(String text, String field, int maxLength)
            throws ValidationException {
        String value = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        if (value.isEmpty()) {
            throw new ValidationException(field + " cannot be empty.");
        }
        if (value.length() > maxLength) {
            throw new ValidationException(field + " can have at most " + maxLength
                    + " characters.");
        }
        return value;
    }
}
