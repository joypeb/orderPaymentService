package com.joypeb.backend.payment;

import java.time.OffsetDateTime;
import java.util.UUID;

record Payment(UUID paymentId, UUID orderId, long amount, String currency, String status,
               OffsetDateTime createdAt, OffsetDateTime updatedAt) {
}
