package com.joypeb.backend.order;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

interface OrderRepository extends Repository<Order, UUID> {
    Optional<Order> findById(UUID id);

    Optional<Order> findByIdempotencyKey(String key);

    @Modifying
    @NativeQuery("""
            INSERT INTO orders(id, idempotency_key, product_id, quantity, total_amount, currency)
            VALUES (:id, :key, :productId, :quantity, :totalAmount, :currency)
            ON CONFLICT (idempotency_key) DO NOTHING
            """)
    int insert(UUID id, String key, String productId, int quantity, long totalAmount, String currency);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @NativeQuery("""
            UPDATE orders SET status = 'CANCELLED', updated_at = clock_timestamp()
            WHERE id = :id AND status = 'PENDING'
            """)
    int cancelPending(UUID id);
}
