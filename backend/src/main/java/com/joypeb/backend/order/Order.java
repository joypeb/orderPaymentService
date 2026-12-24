package com.joypeb.backend.order;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
class Order {
    @Id
    UUID id;
    String idempotencyKey;
    String productId;
    int quantity;
    long totalAmount;
    String currency;
    String status;
    Instant createdAt;
    Instant updatedAt;

    OrderResponse response() {
        return new OrderResponse(id, productId, quantity, totalAmount, currency, status, createdAt, updatedAt);
    }
}
