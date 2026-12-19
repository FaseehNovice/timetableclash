package service.admin;

import config.ConfigurationException;

import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.util.logging.Level;
import java.util.logging.Logger;

// Turns an exception into a message for the administrator and writes the
// technical details to the log (stderr). Stack traces are never shown in the
// window, and no message ever contains a password.
public final class AdminErrors {
    private static final Logger LOG = Logger.getLogger("timetable.admin");

    private AdminErrors() {
    }

    public static String describe(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof ValidationException || cause instanceof ConfigurationException) {
            return cause.getMessage();
        }
        if (cause instanceof SecurityException) {
            return cause.getMessage();
        }
        if (cause instanceof SQLException sql) {
            LOG.log(Level.WARNING, "Database error " + sql.getErrorCode()
                    + " (SQLState " + sql.getSQLState() + ")", sql);
            return describeSql(sql);
        }
        LOG.log(Level.SEVERE, "Unexpected error in the administration portal", cause);
        return "Something unexpected went wrong. The details were written to the log.";
    }

    public static boolean isSessionEnded(Throwable error) {
        return unwrap(error) instanceof SecurityException;
    }

    private static String describeSql(SQLException sql) {
        String state = sql.getSQLState() == null ? "" : sql.getSQLState();
        if (sql instanceof SQLNonTransientConnectionException
                || sql instanceof SQLTransientConnectionException || state.startsWith("08")) {
            return "Cannot reach the MySQL database. Check that the server is running, "
                    + "then try again.";
        }
        return switch (sql.getErrorCode()) {
            case 1045 -> "MySQL refused the login in database.properties.";
            case 1049 -> "The university_timetable database does not exist. Run sql/schema.sql.";
            case 1062 -> "That record already exists. Refresh the list and try again.";
            case 1146 -> "A table is missing. Create the database with sql/schema.sql.";
            case 1205, 1213 -> "The database was busy with another change. Try again.";
            case 1451 -> "This record is still used by other data, so it was not deleted.";
            case 1452 -> "A linked record no longer exists. Refresh the list and try again.";
            case 3819 -> "A value is outside the range the database allows.";
            default -> "The database reported an error (code " + sql.getErrorCode()
                    + "). Nothing was changed. Details were written to the log.";
        };
    }

    private static Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof java.util.concurrent.ExecutionException
                || cause instanceof java.lang.reflect.InvocationTargetException
                || (cause instanceof RuntimeException && !(cause instanceof SecurityException)
                && cause.getCause() != null && cause.getClass() == RuntimeException.class))
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
