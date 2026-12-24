package com.joypeb.backend.payment;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class PaymentRepository {
    private static final String COLUMNS = "id AS payment_id, order_id, amount, currency, status, created_at, updated_at";
    private final JdbcClient db;

    PaymentRepository(JdbcClient db) {
        this.db = db;
    }

    Optional<Payment> findById(UUID id) {
        return db.sql("SELECT " + COLUMNS + " FROM payments WHERE id = ?")
                .param(id).query(Payment.class).optional();
    }

    Optional<Payment> findByKey(String key) {
        return db.sql("SELECT " + COLUMNS + " FROM payments WHERE idempotency_key = ?")
                .param(key).query(Payment.class).optional();
    }

    boolean orderExists(UUID orderId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM orders WHERE id = ?)")
                .param(orderId).query(Boolean.class).single();
    }

    Optional<Payment> insertPending(String key, UUID orderId) {
        return db.sql("""
                INSERT INTO payments (id, order_id, idempotency_key, amount, currency)
                SELECT gen_random_uuid(), id, ?, total_amount, currency FROM orders
                WHERE id = ? AND status = 'PENDING'
                ON CONFLICT (idempotency_key) DO NOTHING
                RETURNING %s
                """.formatted(COLUMNS))
                .params(key, orderId).query(Payment.class).optional();
    }

    boolean markPaid(UUID orderId) {
        return db.sql("""
                UPDATE orders SET status = 'PAID', updated_at = now()
                WHERE id = ? AND status = 'PENDING'
                """).param(orderId).update() == 1;
    }

    Payment finish(UUID id, String status) {
        return db.sql("UPDATE payments SET status = ?, updated_at = now() WHERE id = ? RETURNING " + COLUMNS)
                .params(status, id).query(Payment.class).single();
    }

    void insertEvent(UUID paymentId) {
        db.sql("""
                INSERT INTO outbox_events (id, payment_id, event_type, payload)
                SELECT :eventId, id, 'payment.succeeded', jsonb_build_object(
                    'eventId', :eventId, 'eventType', 'payment.succeeded', 'occurredAt', updated_at,
                    'paymentId', id, 'orderId', order_id, 'amount', amount, 'currency', currency)
                FROM payments WHERE id = :paymentId RETURNING id
                """).param("eventId", UUID.randomUUID()).param("paymentId", paymentId).query(UUID.class).single();
    }
}
