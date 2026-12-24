package com.joypeb.backend.order;

import java.time.Instant;
import java.util.UUID;

record OrderResponse(UUID orderId, String productId, int quantity, long totalAmount, String currency,
                     String status, Instant createdAt, Instant updatedAt) {
}
