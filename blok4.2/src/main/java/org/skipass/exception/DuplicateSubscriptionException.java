package org.skipass.exception;

/** Проверяемое: Email уже зарегистрирован. */
public class DuplicateSubscriptionException extends Exception {
    public DuplicateSubscriptionException(String message) {
        super(message);
    }
}
