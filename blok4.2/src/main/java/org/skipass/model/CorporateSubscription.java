package org.skipass.model;

import org.skipass.exception.InvalidSubscriptionException;

public class CorporateSubscription extends SkiPass {

    private final int activeLicensesCount;

    public CorporateSubscription(String ownerName, String name, double basePrice, String tariff, int activeLicensesCount) {
        super(ownerName, name, basePrice, tariff);
        if (activeLicensesCount < 1) {
            throw new InvalidSubscriptionException("Количество лицензий должно быть >= 1, получено: " + activeLicensesCount);
        }
        this.activeLicensesCount = activeLicensesCount;
    }

    public int getActiveLicensesCount() {
        return activeLicensesCount;
    }

    /** Корпоративным клиентам промокоды не применяются. */
    @Override
    public void addPromo(PromoCode promo) {
        throw new UnsupportedOperationException("Корпоративным клиентам промокоды не применяются");
    }

    @Override
    public double calculateBillingPrice() {
        return round2(getBasePrice() * getTariffCoefficient() * activeLicensesCount + calculateInstructorsCost());
    }
}
