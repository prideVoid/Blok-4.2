package org.skipass;

import org.skipass.billing.Billing;
import org.skipass.exception.DuplicateSubscriptionException;
import org.skipass.exception.InsufficientFundsException;
import org.skipass.exception.InvalidEmailException;
import org.skipass.exception.InvalidPromoCodeException;
import org.skipass.exception.InvalidSubscriptionException;
import org.skipass.exception.PromoCodeExpiredException;
import org.skipass.exception.SubscriptionNotFoundException;
import org.skipass.model.PromoCode;
import org.skipass.model.SkiPass;
import org.skipass.model.UserSubscription;
import org.skipass.repository.SubscriptionRepository;
import org.skipass.service.NotificationService;
import org.skipass.service.SubscriptionGenerator;
import org.skipass.service.impl.EmailNotification;
import org.skipass.service.impl.SmsNotification;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class    Main {

    // файл БД появится в папке ./data рядом с проектом
    private static final String JDBC_URL = "jdbc:h2:./data/skipass_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASS = "";

    public static void main(String[] args) {
        SubscriptionRepository repository = new SubscriptionRepository(JDBC_URL, DB_USER, DB_PASS);
        repository.initDatabase();
        Billing billing = new Billing(new EmailNotification(), repository);

        // первый запуск: БД пустая -> генерируем и оплачиваем; следующие запуски: просто читаем из файла
        if (billing.getRegisteredCount() == 0) {
            int count = 50;//20 + new Random().nextInt(31);
            System.out.println(">>> БД пустая. Генерация " + count + " пользователей через Datafaker...");
            int skipped = new SubscriptionGenerator().generate(billing, count);
            System.out.println(">>> Сохранено в БД: " + count + " (пропущено email: " + skipped + ")");
            payFirstFive(billing);
        } else {
            System.out.println(">>> В БД уже есть данные (" + billing.getRegisteredCount()
                    + " подписок) — читаем из файла ./data/skipass_db.mv.db");
        }

        System.out.println();
        billing.printStats();

        System.out.println("\n=== VIP-клиенты (цена > 10 000) ===");
        billing.findVipClients(10_000).stream()
                .limit(10)
                .forEach(s -> System.out.printf("  %s (%s) — %.2f руб.%n",
                        s.getOwnerName(), s.getName(), s.calculateBillingPrice()));

        demonstrateNotifications(repository);
        demonstrateExceptions(billing);
    }

    private static void payFirstFive(Billing billing) {
        System.out.println("\n=== Оплата первых 5 пользователей ===");
        List<String> emails = billing.getEmails().stream().limit(5).toList();
        for (String email : emails) {
            try {
                billing.processPaymentByEmail(email);
            } catch (SubscriptionNotFoundException | InsufficientFundsException e) {
                System.out.println("Ошибка оплаты: " + e.getMessage());
            }
        }
    }

    private static void demonstrateNotifications(SubscriptionRepository repository) {
        System.out.println("\n=== Уведомления первым 5 клиентам из БД ===");
        NotificationService emailService = new EmailNotification();
        NotificationService smsService = new SmsNotification();

        Map<String, SkiPass> all = repository.findAll();
        all.entrySet().stream().limit(5).forEach(entry -> {
            SkiPass sub = entry.getValue();
            String message = "Ски-пасс " + sub.getName() + " для " + sub.getOwnerName()
                    + ". Цена: " + sub.calculateBillingPrice() + " руб.";
            emailService.sendNotification(message, entry.getKey());
            if (sub.getPhone() != null) {
                smsService.sendNotification(message, sub.getPhone());
            }
        });
    }

    private static void demonstrateExceptions(Billing billing) {
        System.out.println("\n=== Демонстрация исключений ===");

        try {
            billing.processPaymentByEmail("fake@mail.com");
        } catch (SubscriptionNotFoundException | InsufficientFundsException e) {
            System.out.println("SubscriptionNotFound: " + e.getMessage());
        }

        try {
            String existing = billing.getEmails().get(0);
            billing.registerSubscription(existing, new UserSubscription("X", "X", 100.0));
        } catch (DuplicateSubscriptionException e) {
            System.out.println("Duplicate: " + e.getMessage());
        }

        try {
            billing.registerSubscription("bad-email", new UserSubscription("X", "X", 100.0));
        } catch (InvalidEmailException | DuplicateSubscriptionException e) {
            System.out.println("InvalidEmail: " + e.getMessage());
        }

        try {
            new UserSubscription("Test", "Bad", -500.0, "1day");
        } catch (InvalidSubscriptionException e) {
            System.out.println("InvalidSubscription: " + e.getMessage());
        }

        try {
            new PromoCode("BAD CODE", 150, LocalDate.now().plusDays(1));
        } catch (InvalidPromoCodeException e) {
            System.out.println("InvalidPromo: " + e.getMessage());
        }

        try {
            new UserSubscription("Old", "Old", 100.0).addPromo(new PromoCode("OLD", 10, LocalDate.now().minusDays(1)));
        } catch (PromoCodeExpiredException e) {
            System.out.println("PromoExpired: " + e.getMessage());
        }
    }
}
