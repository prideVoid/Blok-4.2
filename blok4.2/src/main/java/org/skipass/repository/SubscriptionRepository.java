package org.skipass.repository;

import org.skipass.exception.DataAccessException;
import org.skipass.model.CorporateSubscription;
import org.skipass.model.Instructor;
import org.skipass.model.InstructorBooking;
import org.skipass.model.PromoCode;
import org.skipass.model.SkiPass;
import org.skipass.model.UserSubscription;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Хранение подписок в БД через JDBC. Каждый запрос — PreparedStatement, соединения закрываются через try-with-resources. */
public class SubscriptionRepository {

    private static final String TYPE_USER = "USER";
    private static final String TYPE_CORPORATE = "CORPORATE";

    private final String jdbcUrl;
    private final String user;
    private final String password;

    /** Кусок работы, который выполняется внутри одной транзакции. */
    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection conn) throws SQLException;
    }

    public SubscriptionRepository(String jdbcUrl, String user, String password) {
        this.jdbcUrl = jdbcUrl;
        this.user = user;
        this.password = password;
    }

    public SubscriptionRepository(String jdbcUrl) {
        this(jdbcUrl, "sa", "");
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, user, password);
    }

    // ======================= инициализация =======================

    /** Создаёт таблицы из schema.sql (если их ещё нет). */
    public void initDatabase() {
        String script = readSchemaFile();
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            for (String sql : script.split(";")) {
                String trimmed = sql.trim();
                if (!trimmed.isEmpty()) {
                    stmt.execute(trimmed);
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось инициализировать БД", e);
        }
    }

    private String readSchemaFile() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("schema.sql")) {
            if (in == null) {
                throw new DataAccessException("Файл schema.sql не найден в resources");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataAccessException("Ошибка чтения schema.sql", e);
        }
    }

    // ======================= запись =======================

    /** Сохраняет подписку целиком (создаёт или обновляет) в одной транзакции. */
    public void save(String email, SkiPass sub) {
        inTransaction("Не удалось сохранить подписку " + email, conn -> writeSubscription(conn, email, sub));
    }

    /** Сохраняет подписку и запись об оплате атомарно: либо всё, либо ничего. */
    public void savePayment(String email, SkiPass sub, double amount) {
        inTransaction("Не удалось сохранить оплату для " + email, conn -> {
            writeSubscription(conn, email, sub);
            insertPayment(conn, email, amount);
        });
    }

    private void inTransaction(String errorMessage, TransactionWork work) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                work.execute(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException(errorMessage, e);
        }
    }

    private void writeSubscription(Connection conn, String email, SkiPass sub) throws SQLException {
        final String update = """
                UPDATE subscriptions
                SET owner_name = ?, phone = ?, sub_type = ?, plan_name = ?, tariff = ?,
                    base_price = ?, licenses_count = ?, balance = ?
                WHERE email = ?
                """;
        final String insert = """
                INSERT INTO subscriptions
                    (email, owner_name, phone, sub_type, plan_name, tariff,
                     base_price, licenses_count, balance)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        int updated;
        try (PreparedStatement ps = conn.prepareStatement(update)) {
            bindSubscriptionFields(ps, sub, 0);
            ps.setString(9, email);
            updated = ps.executeUpdate();
        }
        if (updated == 0) {
            try (PreparedStatement ps = conn.prepareStatement(insert)) {
                ps.setString(1, email);
                bindSubscriptionFields(ps, sub, 1);
                ps.executeUpdate();
            }
        }

        // дочерние записи пересоздаём; платежи не трогаем
        deleteByEmail(conn, "DELETE FROM subscription_options WHERE subscription_email = ?", email);
        deleteByEmail(conn, "DELETE FROM subscription_promos WHERE subscription_email = ?", email);
        insertOptions(conn, email, sub);
        insertPromos(conn, email, sub);
    }

    /** Заполняет 8 полей подписки, начиная с параметра offset + 1. */
    private void bindSubscriptionFields(PreparedStatement ps, SkiPass sub, int offset) throws SQLException {
        boolean corporate = sub instanceof CorporateSubscription;
        ps.setString(offset + 1, sub.getOwnerName());
        ps.setString(offset + 2, sub.getPhone());
        ps.setString(offset + 3, corporate ? TYPE_CORPORATE : TYPE_USER);
        ps.setString(offset + 4, sub.getName());
        ps.setString(offset + 5, sub.getTariff());
        ps.setDouble(offset + 6, sub.getBasePrice());
        ps.setInt(offset + 7, corporate ? ((CorporateSubscription) sub).getActiveLicensesCount() : 1);
        ps.setDouble(offset + 8, sub.getBalance());
    }

    private void deleteByEmail(Connection conn, String sql, String email) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.executeUpdate();
        }
    }

    private void insertOptions(Connection conn, String email, SkiPass sub) throws SQLException {
        final String sql = """
                INSERT INTO subscription_options
                    (subscription_email, instructor_name, cost_per_hour, option_hours)
                VALUES (?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (InstructorBooking booking : sub.getInstructorBookings()) {
                ps.setString(1, email);
                ps.setString(2, booking.getInstructor().getName());
                ps.setDouble(3, booking.getInstructor().getCost());
                ps.setInt(4, booking.getHours());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertPromos(Connection conn, String email, SkiPass sub) throws SQLException {
        final String sql = """
                INSERT INTO subscription_promos
                    (subscription_email, promo_code, promo_discount, promo_expiration)
                VALUES (?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PromoCode promo : sub.getAppliedPromos()) {
                ps.setString(1, email);
                ps.setString(2, promo.getCode());
                ps.setDouble(3, promo.getDiscountPercent());
                ps.setDate(4, Date.valueOf(promo.getExpirationDate()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void insertPayment(Connection conn, String email, double amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO payments (subscription_email, amount) VALUES (?, ?)")) {
            ps.setString(1, email);
            ps.setDouble(2, amount);
            ps.executeUpdate();
        }
    }

    // ======================= чтение =======================

    public Optional<SkiPass> findByEmail(String email) {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM subscriptions WHERE email = ?")) {
            ps.setString(1, email);
            SkiPass sub;
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                sub = mapRow(rs);
            }
            loadChildren(conn, email, sub);
            return Optional.of(sub);
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка поиска подписки " + email, e);
        }
    }

    /** Все подписки: email -> подписка (отсортировано по email). */
    public Map<String, SkiPass> findAll() {
        Map<String, SkiPass> result = new LinkedHashMap<>();
        try (Connection conn = getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM subscriptions ORDER BY email");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("email"), mapRow(rs));
                }
            }
            for (Map.Entry<String, SkiPass> entry : result.entrySet()) {
                loadChildren(conn, entry.getKey(), entry.getValue());
            }
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка чтения всех подписок", e);
        }
        return result;
    }

    public boolean existsByEmail(String email) {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM subscriptions WHERE email = ?")) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка проверки email " + email, e);
        }
    }

    public int count() {
        return (int) queryLong("SELECT COUNT(*) FROM subscriptions");
    }

    public int countPayments() {
        return (int) queryLong("SELECT COUNT(*) FROM payments");
    }

    public double sumPayments() {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COALESCE(SUM(amount), 0) FROM payments");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getDouble(1);
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка подсчёта суммы платежей", e);
        }
    }

    private long queryLong(String sql) {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка выполнения запроса: " + sql, e);
        }
    }

    // ======================= маппинг =======================

    private SkiPass mapRow(ResultSet rs) throws SQLException {
        String ownerName = rs.getString("owner_name");
        String planName = rs.getString("plan_name");
        String tariff = rs.getString("tariff");
        double basePrice = rs.getDouble("base_price");

        SkiPass sub;
        if (TYPE_CORPORATE.equals(rs.getString("sub_type"))) {
            sub = new CorporateSubscription(ownerName, planName, basePrice, tariff, rs.getInt("licenses_count"));
        } else {
            sub = new UserSubscription(ownerName, planName, basePrice, tariff);
        }
        sub.setPhone(rs.getString("phone"));
        sub.setEmail(rs.getString("email"));

        double balance = rs.getDouble("balance");
        if (balance > 0) {
            sub.deposit(balance);
        }
        return sub;
    }

    /** Подгружает опции (инструкторов) и промокоды подписки. */
    private void loadChildren(Connection conn, String email, SkiPass sub) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT instructor_name, cost_per_hour, option_hours FROM subscription_options "
                        + "WHERE subscription_email = ? ORDER BY id")) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Instructor instructor = new Instructor(rs.getString("instructor_name"), rs.getDouble("cost_per_hour"));
                    sub.hireInstructor(instructor, rs.getInt("option_hours"));
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT promo_code, promo_discount, promo_expiration FROM subscription_promos "
                        + "WHERE subscription_email = ? ORDER BY id")) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sub.restorePromo(new PromoCode(
                            rs.getString("promo_code"),
                            rs.getDouble("promo_discount"),
                            rs.getDate("promo_expiration").toLocalDate()));
                }
            }
        }
    }
}
