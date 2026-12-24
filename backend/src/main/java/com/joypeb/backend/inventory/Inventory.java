package com.joypeb.backend.inventory;

import com.joypeb.backend.common.ApiException;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import org.hibernate.annotations.UpdateTimestamp;
import org.springframework.http.HttpStatus;

import java.time.Instant;

@Entity
public class Inventory {
    @Id
    private String productId;
    private int availableQuantity;
    @Version
    private long version;
    @UpdateTimestamp
    private Instant updatedAt;

    public void reserve(int quantity) {
        if (availableQuantity < quantity) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "판매 가능한 재고가 부족합니다.");
        }
        availableQuantity -= quantity;
    }

    public void restore(int quantity) {
        availableQuantity = Math.addExact(availableQuantity, quantity);
    }
}
