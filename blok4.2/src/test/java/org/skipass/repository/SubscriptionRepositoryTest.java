package org.skipass.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.skipass.model.CorporateSubscription;
import org.skipass.model.Instructor;
import org.skipass.model.PromoCode;
import org.skipass.model.SkiPass;
import org.skipass.model.UserSubscription;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubscriptionRepositoryTest {

    private static final double DELTA = 0.01;

    private SubscriptionRepository repository;

    @BeforeEach
    void setUp() {
        // у каждого теста своя пустая БД в памяти, тесты не влияют друг на друга
        String url = "jdbc:h2:mem:test_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        repository = new SubscriptionRepository(url, "sa", "");
        repository.initDatabase();
    }

    @Test
    @DisplayName("save -> findByEmail: цена, телефон, 2 опции, 2 промокода, баланс совпадают")
    void saveAndLoadUserSubscriptionWithOptionsAndPromos() throws Exception {
        UserSubscription sub = new UserSubscription("Ivan", "Day Pass", 3000.0, "1day");
        sub.setPhone("+79001234567");
        sub.hireInstructor(new Instructor("Pasha", 1000.0), 2);
        sub.hireInstructor(new Instructor("Anna", 800.0), 1);
        sub.addPromo(new PromoCode("WINTER10", 10, LocalDate.now().plusMonths(1)));
        sub.addPromo(new PromoCode("FRIEND5", 5, LocalDate.now().plusMonths(1)));
        sub.deposit(7000);
        double expectedPrice = sub.calculateBillingPrice();

        repository.save("ivan@test.com", sub);
        Optional<SkiPass> loaded = repository.findByEmail("ivan@test.com");

        assertTrue(loaded.isPresent());
        SkiPass result = loaded.get();
        assertEquals(expectedPrice, result.calculateBillingPrice(), DELTA);
        assertEquals("Ivan", result.getOwnerName());
        assertEquals("+79001234567", result.getPhone());
        assertEquals(2, result.getInstructorBookings().size());
        assertEquals(2, result.getAppliedPromos().size());
        assertEquals(7000.0, result.getBalance(), DELTA);
    }

    @Test
    @DisplayName("Корпоративная подписка сохраняется вместе с числом лицензий")
    void saveAndLoadCorporateSubscription() {
        CorporateSubscription corp = new CorporateSubscription("Company", "Corp", 3000.0, "3days", 5);
        corp.hireInstructor(new Instructor("Pasha", 1000.0));
        repository.save("corp@company.com", corp);

        SkiPass result = repository.findByEmail("corp@company.com").orElseThrow();

        assertTrue(result instanceof CorporateSubscription);
        assertEquals(5, ((CorporateSubscription) result).getActiveLicensesCount());
        assertEquals(37000.0, result.calculateBillingPrice(), DELTA);
    }

    @Test
    @DisplayName("findByEmail для несуществующего email возвращает пустой Optional")
    void findByEmailReturnsEmptyForMissing() {
        assertTrue(repository.findByEmail("nobody@test.com").isEmpty());
    }

    @Test
    @DisplayName("findAll возвращает всех сохранённых")
    void findAllReturnsAllSaved() {
        repository.save("a@test.com", new UserSubscription("A", "PlanA", 1000.0, "1day"));
        repository.save("b@test.com", new UserSubscription("B", "PlanB", 2000.0, "3days"));

        assertEquals(2, repository.findAll().size());
        assertEquals(2, repository.count());
    }

    @Test
    @DisplayName("Повторный save обновляет запись и не дублирует опции")
    void saveTwiceUpdatesWithoutDuplicates() {
        UserSubscription sub = new UserSubscription("Ivan", "Day", 1000.0, "1day");
        sub.hireInstructor(new Instructor("Pasha", 500.0), 1);
        repository.save("ivan@test.com", sub);

        sub.hireInstructor(new Instructor("Anna", 700.0), 2);
        repository.save("ivan@test.com", sub);

        SkiPass result = repository.findByEmail("ivan@test.com").orElseThrow();
        assertEquals(1, repository.count());
        assertEquals(2, result.getInstructorBookings().size());
    }

    @Test
    @DisplayName("Просроченный промокод всё равно восстанавливается из БД")
    void expiredPromoIsRestoredFromDatabase() {
        UserSubscription sub = new UserSubscription("Ivan", "Day", 1000.0, "1day");
        sub.restorePromo(new PromoCode("OLD10", 10, LocalDate.now().minusDays(3)));
        repository.save("ivan@test.com", sub);

        SkiPass result = repository.findByEmail("ivan@test.com").orElseThrow();

        assertEquals(1, result.getAppliedPromos().size());
        assertEquals(900.0, result.calculateBillingPrice(), DELTA);
    }
}
