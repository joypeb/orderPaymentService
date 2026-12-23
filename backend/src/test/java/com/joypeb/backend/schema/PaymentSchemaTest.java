package com.joypeb.backend.schema;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Bound PostgreSQL reads during transaction setup, commit and rollback as well as statements.
@SpringBootTest(properties = "spring.datasource.hikari.data-source-properties[socketTimeout]=15")
@Transactional
class PaymentSchemaTest {
    private static final String ORDER = """
            INSERT INTO orders(id, idempotency_key, product_id, quantity, total_amount)
            VALUES (?, ?, ?, ?, 1299)
            """;
    private static final String PAYMENT = """
            INSERT INTO payments(id, order_id, idempotency_key, amount, currency, status)
            VALUES (gen_random_uuid(), ?, ?, ?, ?, ?)
            """;
    private static final String EVENT = """
            INSERT INTO outbox_events(id, payment_id, event_type, payload)
            SELECT ?, id, 'payment.succeeded', '{}' FROM payments WHERE order_id = ? AND status = 'SUCCEEDED'
            """;
    private static final String DELIVERY = """
            INSERT INTO webhook_deliveries(id, event_id, target_url)
            VALUES (gen_random_uuid(), ?, 'https://example.org/hook')
            """;

    @Autowired JdbcTemplate db;
    @Autowired DataSource dataSource;

    private final UUID order = UUID.randomUUID();
    private final UUID event = UUID.randomUUID();
    private final String key = order.toString();

    @BeforeEach
    void createOrder() {
        db.update("INSERT INTO inventory(product_id, available_quantity) VALUES (?, 1)", key);
        db.update(ORDER, order, key, key, 1);
    }

    private void rejects(String state, String sql, Object... args) {
        assertThatThrownBy(() -> db.update(sql, args))
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        error -> assertThat(error.getSQLState()).isEqualTo(state));
    }

    private void createEvent() {
        db.update(PAYMENT, order, key, 1299, "GBP", "SUCCEEDED");
        assertThat(db.update(EVENT, event, order)).isOne();
    }

    // SPEC-001-AC1
    @Test
    void flywayCreatesFiveBusinessTables() {
        assertThat(db.queryForList("SELECT version FROM flyway_schema_history WHERE success", String.class))
                .containsExactly("1");
        assertThat(db.queryForList("""
                SELECT tablename FROM pg_tables
                WHERE schemaname = current_schema() AND tablename <> 'flyway_schema_history'
                """, String.class)).containsExactlyInAnyOrder(
                "inventory", "orders", "payments", "outbox_events", "webhook_deliveries");
    }

    // SPEC-001-AC2
    @Test
    void negativeStock() {
        rejects("23514", "UPDATE inventory SET available_quantity = -1 WHERE product_id = ?", key);
    }

    // SPEC-001-AC3
    @Test
    void duplicateOrderKey() {
        String otherProduct = key + "-other";
        db.update("INSERT INTO inventory(product_id, available_quantity) VALUES (?, 1)", otherProduct);
        rejects("23505", ORDER, UUID.randomUUID(), key, otherProduct, 1);
    }

    // SPEC-001-AC4
    @Test
    void missingOrder() {
        rejects("23503", PAYMENT, UUID.randomUUID(), key, 1299, "GBP", "PENDING");
    }

    // SPEC-001-AC5
    @Test
    void successAfterFailure() {
        db.update(PAYMENT, order, key, 1299, "GBP", "FAILED");
        assertThat(db.update(PAYMENT, order, key + "-retry", 1299, "GBP", "SUCCEEDED")).isOne();
    }

    // SPEC-001-AC6
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void onlyOneConcurrentSuccessCommits() throws Exception {
        var start = new CyclicBarrier(2);
        var pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var first = pool.submit(() -> attempt(start, key));
            var second = pool.submit(() -> attempt(start, key + "-other"));
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("committed", "23505");
        } finally {
            // close() would wait indefinitely for a stalled task after Future.get times out.
            pool.shutdownNow();
        }
        assertThat(db.queryForList("SELECT status FROM payments WHERE order_id = ?", String.class, order))
                .containsExactly("SUCCEEDED");
    }

    private String attempt(CyclicBarrier start, String paymentKey) throws Exception {
        try (var connection = dataSource.getConnection();
             var insert = connection.prepareStatement(PAYMENT)) {
            connection.setAutoCommit(false);
            insert.setQueryTimeout(10);
            insert.setObject(1, order);
            insert.setString(2, paymentKey);
            insert.setLong(3, 1299);
            insert.setString(4, "GBP");
            insert.setString(5, "SUCCEEDED");
            // PostgreSQL starts the transaction on the first statement.
            try (var begin = connection.createStatement()) {
                begin.execute("SELECT 1");
            }
            start.await(10, TimeUnit.SECONDS);
            try {
                insert.executeUpdate();
                connection.commit();
                return "committed";
            } catch (SQLException error) {
                connection.rollback();
                return error.getSQLState();
            }
        }
    }

    // SPEC-001-AC7
    @Test
    void rollbackRestoresOrderAndPaymentAndRemovesEvent() {
        db.update(PAYMENT, order, key, 1299, "GBP", "PENDING");
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();
        assertThat(db.update("UPDATE orders SET status = 'PAID' WHERE id = ?", order)).isOne();
        assertThat(db.update("UPDATE payments SET status = 'SUCCEEDED' WHERE order_id = ?", order)).isOne();
        assertThat(db.update(EVENT, event, order)).isOne();
        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertThat(db.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, order)).isEqualTo("PENDING");
        assertThat(db.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, order)).isEqualTo("PENDING");
        assertThat(db.queryForObject("SELECT count(*) FROM outbox_events WHERE id = ?", Long.class, event)).isZero();
    }

    // SPEC-001-AC8
    @Test
    void duplicateSuccessEvent() {
        createEvent();
        rejects("23505", EVENT, UUID.randomUUID(), order);
    }

    // SPEC-001-AC9
    @Test
    void duplicateDelivery() {
        createEvent();
        db.update(DELIVERY, event);
        rejects("23505", DELIVERY, event);
    }

    // SPEC-001-AC10
    @Test
    void firstAttemptDefaultsToTransactionStart() {
        createEvent();
        db.update(DELIVERY, event);
        assertThat(db.queryForObject("""
                SELECT next_attempt_at = transaction_timestamp() FROM webhook_deliveries WHERE event_id = ?
                """, Boolean.class, event)).isTrue();
    }

    // SPEC-001-AC11
    @ParameterizedTest
    @ValueSource(strings = {"DELIVERED", "DEAD"})
    void closedDeliveryCannotBeScheduled(String status) {
        createEvent();
        db.update(DELIVERY, event);
        rejects("23514", "UPDATE webhook_deliveries SET status = ? WHERE event_id = ?", status, event);
    }

    // SPEC-001-AC13
    @ParameterizedTest
    @ValueSource(strings = {"DELIVERED", "DEAD"})
    void closedDeliveryCannotKeepToken(String status) {
        createEvent();
        db.update(DELIVERY, event);
        rejects("23514", """
                UPDATE webhook_deliveries SET status = ?, next_attempt_at = NULL, claim_token = gen_random_uuid()
                WHERE event_id = ?
                """, status, event);
    }

    // SPEC-001-AC14
    @Test
    void zeroQuantity() {
        rejects("23514", ORDER, UUID.randomUUID(), key + "-other", key, 0);
    }

    // SPEC-001-AC15
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void duplicatePaymentKey(boolean differentOrder) {
        UUID target = order;
        if (differentOrder) {
            target = UUID.randomUUID();
            db.update(ORDER, target, target.toString(), key, 1);
        }
        db.update(PAYMENT, order, key, 1299, "GBP", "FAILED");
        rejects("23505", PAYMENT, target, key, 1299, "GBP", "PENDING");
    }

    // SPEC-001-AC16
    @Test
    void amountMismatch() {
        rejects("23503", PAYMENT, order, key, 1298, "GBP", "PENDING");
    }

    // SPEC-001-AC17
    @Test
    void currencyMismatch() {
        rejects("23503", PAYMENT, order, key, 1299, "USD", "PENDING");
    }

    // SPEC-001-AC18
    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "RETRYING"})
    void activeDeliveryRequiresSchedule(String status) {
        createEvent();
        db.update(DELIVERY, event);
        rejects("23514", "UPDATE webhook_deliveries SET status = ?, next_attempt_at = NULL WHERE event_id = ?", status, event);
    }
}
