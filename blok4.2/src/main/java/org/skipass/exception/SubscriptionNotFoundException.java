package org.skipass.exception;

/** Проверяемое: подписка не найдена в базе. */
public class SubscriptionNotFoundException extends Exception {
    public SubscriptionNotFoundException(String message) {
        super(message);
    }
}
