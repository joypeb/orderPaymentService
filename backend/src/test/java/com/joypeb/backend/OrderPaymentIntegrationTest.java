package com.joypeb.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OrderPaymentIntegrationTest {

    private static final JsonMapper JSON = new JsonMapper();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;

    private String productId;

    @BeforeEach
    void seedInventory() {
        productId = "e2e-" + UUID.randomUUID().toString().substring(0, 8);
        db.update("INSERT INTO inventory (product_id, available_quantity) VALUES (?, ?)", productId, 5);
    }

    @Test
    void orderToPaymentE2eAndCancelAfterPaidKeepsStockReserved() throws Exception {
        String orderBody = mvc.perform(post("/api/v1/orders")
                .header("Idempotency-Key", "ord-" + productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"productId":"%s","quantity":2,"totalAmount":4000,"currency":"GBP"}
                    """.formatted(productId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn().getResponse().getContentAsString();
        String orderId = JSON.readTree(orderBody).get("orderId").asString();

        assertThat(availableQuantity()).isEqualTo(3);

        mvc.perform(post("/api/v1/payments")
                .header("Idempotency-Key", "pay-" + productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"orderId":"%s"}
                    """.formatted(orderId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("SUCCEEDED"))
            .andExpect(jsonPath("$.amount").value(4000))
            .andExpect(jsonPath("$.currency").value("GBP"));

        mvc.perform(get("/api/v1/orders/{orderId}", orderId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PAID"));

        // 결제가 먼저 확정된 주문은 취소할 수 없으며 재고도 복원되지 않는다.
        mvc.perform(post("/api/v1/orders/{orderId}/cancel", orderId))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));

        assertThat(availableQuantity()).isEqualTo(3);
        assertThat(db.queryForObject(
            "SELECT COUNT(*) FROM outbox_events e JOIN payments p ON e.payment_id = p.id WHERE p.order_id = ?::uuid",
            Integer.class, orderId)).isEqualTo(1);
    }

    @Test
    void cancelBeforePaymentRejectsPaymentWithoutLeavingRows() throws Exception {
        String orderBody = mvc.perform(post("/api/v1/orders")
                .header("Idempotency-Key", "ord-cancel-" + productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"productId":"%s","quantity":2,"totalAmount":4000}
                    """.formatted(productId)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        String orderId = JSON.readTree(orderBody).get("orderId").asString();

        mvc.perform(post("/api/v1/orders/{orderId}/cancel", orderId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(availableQuantity()).isEqualTo(5);

        // 취소가 먼저 확정된 주문은 결제를 거부하고 결제·이벤트 행을 남기지 않는다.
        mvc.perform(post("/api/v1/payments")
                .header("Idempotency-Key", "pay-cancel-" + productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"orderId":"%s"}
                    """.formatted(orderId)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(db.queryForObject(
            "SELECT COUNT(*) FROM payments WHERE order_id = ?::uuid", Integer.class, orderId)).isZero();
        assertThat(availableQuantity()).isEqualTo(5);
    }

    private int availableQuantity() {
        return db.queryForObject(
            "SELECT available_quantity FROM inventory WHERE product_id = ?", Integer.class, productId);
    }
}
