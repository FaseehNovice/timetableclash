package service.admin;

import datastructures.ArrayList;

// A rule was broken. The message is written for the administrator and the
// operation changed nothing.
public final class ValidationException extends Exception {
    public ValidationException(String message) {
        super(message);
    }

    public static ValidationException of(ArrayList<String> problems) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < problems.size(); i++) {
            if (i > 0) {
                text.append('\n');
            }
            text.append(problems.size() > 1 ? "• " : "").append(problems.get(i));
        }
        return new ValidationException(text.toString());
    }
}
