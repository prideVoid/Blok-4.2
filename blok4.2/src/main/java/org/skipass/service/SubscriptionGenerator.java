package org.skipass.service;

import net.datafaker.Faker;
import org.skipass.billing.Billing;
import org.skipass.exception.DuplicateSubscriptionException;
import org.skipass.exception.InvalidEmailException;
import org.skipass.exception.PromoCodeExpiredException;
import org.skipass.model.CorporateSubscription;
import org.skipass.model.Instructor;
import org.skipass.model.PromoCode;
import org.skipass.model.SkiPass;
import org.skipass.model.UserSubscription;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;

/** Генерирует тестовых пользователей через Datafaker и сохраняет их в БД через Billing. */
public class SubscriptionGenerator {

    private static final List<String> TARIFFS = List.of("1day", "3days", "morning");
    private static final List<Instructor> INSTRUCTORS = List.of(
            new Instructor("Pasha", 1000.0),
            new Instructor("Anna", 800.0),
            new Instructor("Max", 1200.0),
            new Instructor("Olga", 900.0));

    private final Faker faker = new Faker();
    private final Random random = new Random();

    /**
     * Создаёт и сохраняет count новых пользователей.
     * @return сколько сгенерированных email пришлось пропустить (дубликат или невалидный формат)
     */
    public int generate(Billing billing, int count) {
        int created = 0;
        int skipped = 0;
        while (created < count) {
            String email = faker.internet().emailAddress();
            try {
                billing.registerSubscription(email, createRandomSubscription());
                created++;
            } catch (DuplicateSubscriptionException | InvalidEmailException e) {
                skipped++;
            }
        }
        return skipped;
    }

    private SkiPass createRandomSubscription() {
        String owner = faker.name().fullName();
        String tariff = TARIFFS.get(random.nextInt(TARIFFS.size()));
        double basePrice = 1000.0 + random.nextInt(9) * 500.0;

        SkiPass sub;
        if (random.nextInt(5) == 0) {
            sub = new CorporateSubscription(owner, "Corporate " + tariff, basePrice, tariff, 1 + random.nextInt(10));
        } else {
            sub = new UserSubscription(owner, "Pass " + tariff, basePrice, tariff);
            addRandomPromo(sub);
        }
        sub.setPhone(String.format("+79%09d", random.nextInt(1_000_000_000)));

        int optionsCount = random.nextInt(4); // 0..3 инструктора
        for (int i = 0; i < optionsCount; i++) {
            sub.hireInstructor(INSTRUCTORS.get(random.nextInt(INSTRUCTORS.size())), 1 + random.nextInt(3));
        }
        sub.deposit(1_000_000.0);
        return sub;
    }

    private void addRandomPromo(SkiPass sub) {
        if (random.nextBoolean()) {
            return;
        }
        try {
            double discount = 5.0 + random.nextInt(4) * 5.0; // 5, 10, 15, 20
            sub.addPromo(new PromoCode("SKI" + (int) discount, discount, LocalDate.now().plusDays(30)));
        } catch (PromoCodeExpiredException e) {
            throw new IllegalStateException("Сгенерирован просроченный промокод", e);
        }
    }
}
