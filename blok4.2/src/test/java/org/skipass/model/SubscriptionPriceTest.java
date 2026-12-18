package org.skipass.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.skipass.exception.InvalidPromoCodeException;
import org.skipass.exception.InvalidSubscriptionException;
import org.skipass.exception.PromoCodeExpiredException;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SubscriptionPriceTest {

    private static final double DELTA = 0.001;

    @Test
    @DisplayName("Цена: тариф 3days + 2 инструктора + промокод 10%")
    void calculatePriceWithTariffOptionsAndPromo() throws PromoCodeExpiredException {
        UserSubscription sub = new UserSubscription("Ivan", "3 Days", 3000.0, "3days");
        sub.hireInstructor(new Instructor("Pasha", 1000.0), 2);
        sub.hireInstructor(new Instructor("Anna", 500.0), 1);
        sub.addPromo(new PromoCode("WINTER10", 10, LocalDate.now().plusDays(5)));

        // (3000 * 2.4 + 2000 + 500) * 0.9 = 8730
        assertEquals(8730.0, sub.calculateBillingPrice(), DELTA);
    }

    @Test
    @DisplayName("Исключение: отрицательная цена подписки")
    void negativePriceThrowsInvalidSubscriptionException() {
        assertThrows(InvalidSubscriptionException.class,
                () -> new UserSubscription("Ivan", "Bad", -500.0, "1day"));
    }

    @Test
    @DisplayName("Корпоративная цена: тариф * лицензии + инструктор")
    void corporatePriceDependsOnLicensesCount() {
        CorporateSubscription corp = new CorporateSubscription("Company", "Corp", 3000.0, "3days", 5);
        corp.hireInstructor(new Instructor("Pasha", 1000.0));

        // 3000 * 2.4 * 5 + 1000 = 37000
        assertEquals(37000.0, corp.calculateBillingPrice(), DELTA);
    }

    @Test
    @DisplayName("Исключение: просроченный промокод")
    void expiredPromoThrowsPromoCodeExpiredException() {
        UserSubscription sub = new UserSubscription("Ivan", "Day", 1000.0, "1day");
        PromoCode oldPromo = new PromoCode("OLD", 10, LocalDate.now().minusDays(1));

        assertThrows(PromoCodeExpiredException.class, () -> sub.addPromo(oldPromo));
    }

    @Test
    @DisplayName("Исключение: промокод с пробелом и скидкой больше 100%")
    void invalidPromoCodeThrowsInvalidPromoCodeException() {
        LocalDate future = LocalDate.now().plusDays(1);

        assertThrows(InvalidPromoCodeException.class, () -> new PromoCode("BAD CODE", 10, future));
        assertThrows(InvalidPromoCodeException.class, () -> new PromoCode("OK", 150, future));
    }

    @Test
    @DisplayName("Исключение: телефон в неверном формате")
    void invalidPhoneThrowsInvalidSubscriptionException() {
        UserSubscription sub = new UserSubscription("Ivan", "Day", 1000.0, "1day");

        assertThrows(InvalidSubscriptionException.class, () -> sub.setPhone("12345"));
    }
}
