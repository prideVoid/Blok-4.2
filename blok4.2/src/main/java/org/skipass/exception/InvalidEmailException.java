package org.skipass.exception;

/** Непроверяемое: Email не прошёл валидацию. */
public class InvalidEmailException extends RuntimeException {
    public InvalidEmailException(String message) {
        super(message);
    }
}
