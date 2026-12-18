package org.skipass.exception;

/** Проверяемое: у промокода истёк срок действия. */
public class PromoCodeExpiredException extends Exception {
    public PromoCodeExpiredException(String message) {
        super(message);
    }
}
