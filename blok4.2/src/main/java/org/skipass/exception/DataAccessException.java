package org.skipass.exception;

/** Непроверяемое: техническая ошибка работы с БД (JDBC). */
public class DataAccessException extends RuntimeException {
    public DataAccessException(String message) {
        super(message);
    }

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
