package org.skipass.billing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.skipass.exception.DuplicateSubscriptionException;
import org.skipass.exception.InsufficientFundsException;
import org.skipass.exception.InvalidEmailException;
import org.skipass.exception.SubscriptionNotFoundException;
import org.skipass.model.SkiPass;
import org.skipass.model.UserSubscription;
import org.skipass.repository.SubscriptionRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingTest {

    private static final double DELTA = 0.001;

    private SubscriptionRepository repository;
    private Billing billing;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:billing_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        repository = new SubscriptionRepository(url, "sa", "");
        repository.initDatabase();
        // уведомления в тестах не нужны — подставляем пустую лямбду
        billing = new Billing((message, recipient) -> { }, repository);
    }

    private UserSubscription sub(String owner, double price, String tariff) {
        UserSubscription sub = new UserSubscription(owner, "Pass", price, tariff);
        sub.deposit(100000.0);
        return sub;
    }

    @Test
    @DisplayName("Оплата списывает баланс, сохраняет платёж и данные остаются в БД")
    void successfulPaymentIsPersisted()
            throws DuplicateSubscriptionException, SubscriptionNotFoundException, InsufficientFundsException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "1day"));

        billing.processPaymentByEmail("a@mail.com");

        assertEquals(99000.0, repository.findByEmail("a@mail.com").orElseThrow().getBalance(), DELTA);
        assertEquals(1, billing.getPaidSubscribersCount());
        assertEquals(1000.0, billing.getPaidRevenue(), DELTA);
    }

    @Test
    @DisplayName("Платежи не пропадают при повторном сохранении подписки")
    void paymentsSurviveSubscriptionResave()
            throws DuplicateSubscriptionException, SubscriptionNotFoundException, InsufficientFundsException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "1day"));
        billing.processPaymentByEmail("a@mail.com");
        billing.processPaymentByEmail("a@mail.com");

        assertEquals(2, billing.getPaidSubscribersCount());
        assertEquals(2000.0, billing.getPaidRevenue(), DELTA);
    }

    @Test
    @DisplayName("Исключение: оплата несуществующего email")
    void paymentForUnknownEmailThrowsSubscriptionNotFoundException() {
        assertThrows(SubscriptionNotFoundException.class, () -> billing.processPaymentByEmail("fake@mail.com"));
    }

    @Test
    @DisplayName("Исключение: повторная регистрация того же email")
    void duplicateEmailThrowsDuplicateSubscriptionException() throws DuplicateSubscriptionException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "1day"));

        assertThrows(DuplicateSubscriptionException.class,
                () -> billing.registerSubscription("a@mail.com", sub("A2", 2000.0, "1day")));
    }

    @Test
    @DisplayName("Исключение: некорректный email при регистрации")
    void badEmailThrowsInvalidEmailException() {
        assertThrows(InvalidEmailException.class,
                () -> billing.registerSubscription("bad-email", sub("A", 1000.0, "1day")));
    }

    @Test
    @DisplayName("Исключение: на балансе не хватает денег, платёж не записывается")
    void paymentWithoutMoneyThrowsInsufficientFundsException() throws DuplicateSubscriptionException {
        billing.registerSubscription("poor@mail.com", new UserSubscription("Poor", "Pass", 1000.0, "1day"));

        assertThrows(InsufficientFundsException.class, () -> billing.processPaymentByEmail("poor@mail.com"));
        assertEquals(0, billing.getPaidSubscribersCount());
    }

    @Test
    @DisplayName("Stream: findVipClients возвращает только подписки дороже порога")
    void findVipClientsReturnsOnlyMoreExpensiveThanThreshold() throws DuplicateSubscriptionException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "1day"));
        billing.registerSubscription("b@mail.com", sub("B", 3000.0, "1day"));
        billing.registerSubscription("c@mail.com", sub("C", 5000.0, "1day"));

        List<SkiPass> vip = billing.findVipClients(2000.0);

        assertEquals(2, vip.size());
        assertTrue(vip.stream().allMatch(s -> s.calculateBillingPrice() > 2000.0));
    }

    @Test
    @DisplayName("Stream: calculateTotalRevenue суммирует цены всех подписок")
    void calculateTotalRevenueSumsAllSubscriptions() throws DuplicateSubscriptionException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "1day"));    // 1000
        billing.registerSubscription("b@mail.com", sub("B", 2000.0, "morning")); // 1600
        billing.registerSubscription("c@mail.com", sub("C", 1000.0, "3days"));   // 2400

        assertEquals(5000.0, billing.calculateTotalRevenue(), DELTA);
    }

    @Test
    @DisplayName("Stream: countByTariff и groupByTariff")
    void countAndGroupByTariff() throws DuplicateSubscriptionException {
        billing.registerSubscription("a@mail.com", sub("A", 1000.0, "3days"));
        billing.registerSubscription("b@mail.com", sub("B", 1000.0, "3days"));
        billing.registerSubscription("c@mail.com", sub("C", 1000.0, "morning"));

        assertEquals(2, billing.countByTariff("3days"));
        assertEquals(Map.of("3days", 2L, "morning", 1L), billing.groupByTariff());
    }

    @Test
    @DisplayName("Пополнение баланса сохраняется в БД, email подписки заполнен")
    void depositIncreasesBalanceAndIsPersisted() throws DuplicateSubscriptionException, SubscriptionNotFoundException {
        billing.registerSubscription("a@mail.com", new UserSubscription("A", "Pass", 1000.0, "1day"));

        billing.depositByEmail("a@mail.com", 2500.0);

        SkiPass loaded = repository.findByEmail("a@mail.com").orElseThrow();
        assertEquals(2500.0, loaded.getBalance(), DELTA);
        assertEquals("a@mail.com", loaded.getEmail());
    }

    @Test
    @DisplayName("Исключение: пополнение несуществующего клиента")
    void depositForUnknownEmailThrowsSubscriptionNotFoundException() {
        assertThrows(SubscriptionNotFoundException.class, () -> billing.depositByEmail("fake@mail.com", 100.0));
    }
}
