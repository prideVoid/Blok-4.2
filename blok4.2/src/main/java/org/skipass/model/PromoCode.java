package org.skipass.model;

import org.skipass.exception.InvalidPromoCodeException;
import org.skipass.exception.PromoCodeExpiredException;

import java.time.LocalDate;

/** Промокод со скидкой в процентах и сроком действия. */
public class PromoCode {

    // только буквы, цифры, '_' и '-' (пробелы и прочие символы запрещены)
    private static final String CODE_REGEX = "^[A-Za-z0-9_-]+$";

    private final String code;
    private final double discountPercent;
    private final LocalDate expirationDate;

    public PromoCode(String code, double discountPercent, LocalDate expirationDate) {
        if (code == null || code.isEmpty()) {
            throw new InvalidPromoCodeException("Код промокода не может быть пустым");
        }
        if (!code.matches(CODE_REGEX)) {
            throw new InvalidPromoCodeException("Промокод '" + code + "' содержит недопустимые символы (пробелы и т.п.)");
        }
        if (discountPercent <= 0 || discountPercent > 100) {
            throw new InvalidPromoCodeException("Скидка должна быть в диапазоне (0; 100], получено: " + discountPercent);
        }
        if (expirationDate == null) {
            throw new InvalidPromoCodeException("Срок действия промокода не указан");
        }
        this.code = code;
        this.discountPercent = discountPercent;
        this.expirationDate = expirationDate;
    }

    public String getCode() {
        return code;
    }

    public double getDiscountPercent() {
        return discountPercent;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }

    public boolean isExpired() {
        return expirationDate.isBefore(LocalDate.now());
    }

    public void checkNotExpired() throws PromoCodeExpiredException {
        if (isExpired()) {
            throw new PromoCodeExpiredException("Срок действия промокода " + code + " истёк " + expirationDate);
        }
    }

    @Override
    public String toString() {
        return code + " (-" + discountPercent + "%)";
    }
}
