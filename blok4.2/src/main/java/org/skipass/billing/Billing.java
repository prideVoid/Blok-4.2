package org.skipass.billing;

import org.skipass.exception.DuplicateSubscriptionException;
import org.skipass.exception.InsufficientFundsException;
import org.skipass.exception.InvalidEmailException;
import org.skipass.exception.SubscriptionNotFoundException;
import org.skipass.model.SkiPass;
import org.skipass.repository.SubscriptionRepository;
import org.skipass.service.NotificationService;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class Billing {

    private static final String EMAIL_REGEX = "^[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$";

    private final NotificationService notificationService;
    private final SubscriptionRepository repository;

    public Billing(NotificationService notificationService, SubscriptionRepository repository) {
        if (notificationService == null) {
            throw new IllegalArgumentException("NotificationService не может быть null");
        }
        if (repository == null) {
            throw new IllegalArgumentException("SubscriptionRepository не может быть null");
        }
        this.notificationService = notificationService;
        this.repository = repository;
    }

    // ======================= регистрация и оплата =======================

    public void registerSubscription(String email, SkiPass sub) throws DuplicateSubscriptionException {
        if (email == null || !email.matches(EMAIL_REGEX)) {
            throw new InvalidEmailException("Некорректный email: '" + email + "'");
        }
        if (sub == null) {
            throw new IllegalArgumentException("Подписка не может быть null");
        }
        if (repository.existsByEmail(email)) {
            throw new DuplicateSubscriptionException("Пользователь с email " + email + " уже зарегистрирован!");
        }
        sub.setEmail(email);
        repository.save(email, sub);
    }

    /** Оплата: уведомление уходит на тот же email. */
    public void processPaymentByEmail(String email) throws SubscriptionNotFoundException, InsufficientFundsException {
        processPaymentByEmail(email, email);
    }

    /** Оплата с отдельным контактом для уведомления (например, номер телефона для SMS). */
    public void processPaymentByEmail(String email, String contact)
            throws SubscriptionNotFoundException, InsufficientFundsException {
        SkiPass sub = repository.findByEmail(email)
                .orElseThrow(() -> new SubscriptionNotFoundException(
                        "Пользователь с email " + email + " не зарегистрирован в SkiPass!"));
        double price = sub.calculateBillingPrice();
        sub.charge(price);
        repository.savePayment(email, sub, price); // списание баланса и платёж — одной транзакцией
        notificationService.sendNotification("Чек на " + price + " руб. Ски-пасс: " + sub.getName(), contact);
    }

    /** Пополнение баланса клиента (сохраняется в БД). */
    public void depositByEmail(String email, double amount) throws SubscriptionNotFoundException {
        SkiPass sub = repository.findByEmail(email)
                .orElseThrow(() -> new SubscriptionNotFoundException(
                        "Пользователь с email " + email + " не зарегистрирован в SkiPass!"));
        sub.deposit(amount);
        repository.save(email, sub);
    }

    /** Все подписки для таблицы интерфейса (отсортированы по email). */
    public List<SkiPass> getAllSubscriptions() {
        return List.copyOf(repository.findAll().values());
    }

    // ======================= Stream API =======================

    /** Все подписки, итоговая цена которых строго больше minPrice. */
    public List<SkiPass> findVipClients(double minPrice) {
        return repository.findAll().values().stream()
                .filter(sub -> sub.calculateBillingPrice() > minPrice)
                .collect(Collectors.toList());
    }

    /** Потенциальная выручка по всей базе (сумма итоговых цен всех подписок). */
    public double calculateTotalRevenue() {
        return repository.findAll().values().stream()
                .mapToDouble(SkiPass::calculateBillingPrice)
                .sum();
    }

    /** Количество подписок с заданным тарифом. */
    public long countByTariff(String tariff) {
        return repository.findAll().values().stream()
                .filter(sub -> sub.getTariff().equals(tariff))
                .count();
    }

    /** Группировка: тариф -> количество подписок. */
    public Map<String, Long> groupByTariff() {
        return repository.findAll().values().stream()
                .collect(Collectors.groupingBy(SkiPass::getTariff, TreeMap::new, Collectors.counting()));
    }

    // ======================= данные из БД =======================

    public List<String> getEmails() {
        return List.copyOf(repository.findAll().keySet());
    }

    public int getRegisteredCount() {
        return repository.count();
    }

    /** Количество проведённых платежей (хранится в БД). */
    public int getPaidSubscribersCount() {
        return repository.countPayments();
    }

    /** Фактическая выручка — сумма всех платежей из БД. */
    public double getPaidRevenue() {
        return repository.sumPayments();
    }

    public void printStats() {
        System.out.println("           ОТЧЁТ СИСТЕМЫ");
        System.out.println("Зарегистрировано подписок: " + getRegisteredCount());
        System.out.println("Проведено платежей: " + getPaidSubscribersCount());
        System.out.printf("Фактическая выручка (платежи): %.2f руб.%n", getPaidRevenue());
        System.out.printf("Потенциальная выручка (вся база): %.2f руб.%n", calculateTotalRevenue());
        System.out.println("Подписки по тарифам:");
        groupByTariff().forEach((tariff, count) -> System.out.println("  " + tariff + ": " + count));
    }
}
