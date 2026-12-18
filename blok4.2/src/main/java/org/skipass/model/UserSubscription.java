package org.skipass.model;

public class UserSubscription extends SkiPass {

    public UserSubscription(String ownerName, String name, double basePrice, String tariff) {
        super(ownerName, name, basePrice, tariff);
    }

    public UserSubscription(String ownerName, String name, double basePrice) {
        super(ownerName, name, basePrice, "1day");
    }

    /** (цена * коэффициент тарифа + инструкторы) с учётом всех промокодов. */
    @Override
    public double calculateBillingPrice() {
        double total = getBasePrice() * getTariffCoefficient() + calculateInstructorsCost();
        return round2(applyPromos(total));
    }
}
