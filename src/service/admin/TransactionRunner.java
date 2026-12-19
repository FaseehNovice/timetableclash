package service.admin;

import database.DatabaseConnection;

import java.sql.Connection;
import java.sql.SQLException;

// Runs database work for one administrator session. Every call first checks
// that the session is still signed in, so nothing can reach the database
// after logout. write() runs the work as one transaction: all of it is
// committed, or on any error all of it is rolled back.
public final class TransactionRunner {
    public interface Work<T> {
        T run(Connection connection) throws SQLException, ValidationException;
    }

    private final DatabaseConnection database;
    private final AdminSession session;

    public TransactionRunner(DatabaseConnection database, AdminSession session) {
        this.database = database;
        this.session = session;
    }

    public AdminSession session() {
        return session;
    }

    public <T> T read(Work<T> work) throws SQLException, ValidationException {
        session.requireActive();
        try (Connection connection = database.getConnection()) {
            connection.setReadOnly(true);
            return work.run(connection);
        }
    }

    public <T> T write(Work<T> work) throws SQLException, ValidationException {
        session.requireActive();
        try {
            return attempt(work);
        } catch (SQLException ex) {
            if (!isDeadlock(ex)) {
                throw ex;
            }
            // Another transaction held the same rows; one retry is enough.
            return attempt(work);
        }
    }

    private <T> T attempt(Work<T> work) throws SQLException, ValidationException {
        try (Connection connection = database.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                session.requireActive();
                connection.commit();
                return result;
            } catch (SQLException | ValidationException | RuntimeException ex) {
                rollbackQuietly(connection, ex);
                throw ex;
            }
        }
    }

    private static void rollbackQuietly(Connection connection, Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            cause.addSuppressed(rollbackError);
        }
    }

    private static boolean isDeadlock(SQLException ex) {
        return "40001".equals(ex.getSQLState()) || ex.getErrorCode() == 1213;
    }
}
