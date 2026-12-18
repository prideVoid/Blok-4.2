package org.skipass.exception;

/** Непроверяемое: некорректный промокод (пустой, пробелы, скидка вне (0; 100]). */
public class InvalidPromoCodeException extends RuntimeException {
    public InvalidPromoCodeException(String message) {
        super(message);
    }
}
