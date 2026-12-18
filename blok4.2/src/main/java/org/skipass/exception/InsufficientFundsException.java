package org.skipass.exception;

/** Проверяемое: на балансе не хватает средств для списания. */
public class InsufficientFundsException extends Exception {
    public InsufficientFundsException(String message) {
        super(message);
    }
}
