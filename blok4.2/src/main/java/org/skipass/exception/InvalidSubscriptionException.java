package org.skipass.exception;

/** Непроверяемое: некорректные данные подписки (цена <= 0, пустое имя, плохой тариф и т.д.). */
public class InvalidSubscriptionException extends RuntimeException {
    public InvalidSubscriptionException(String message) {
        super(message);
    }
}
