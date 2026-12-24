package com.joypeb.backend.order;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = "spring.datasource.hikari.data-source-properties[socketTimeout]=15")
@AutoConfigureMockMvc
class OrderApiTest {
    private static final String ORDERS = "/api/v1/orders";
    private static final JsonMapper JSON = new JsonMapper();
    private static final JsonNode MOCK = JSON.readTree(Path.of("../contracts/mocks/orders.v1.json").toFile());

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate transactions;

    private final String key = UUID.randomUUID().toString();
    private final String product = "product-" + key;
    private final ObjectNode input = MOCK.get("createOrderRequest").deepCopy().asObject()
            .put("productId", product).put("quantity", 1);

    @BeforeEach
    void seedStock() {
        db.update("INSERT INTO inventory(product_id, available_quantity, updated_at) VALUES (?, 1, '2000-01-01')", product);
    }

    private RequestBuilder create(String requestKey) {
        return post(ORDERS).header("Idempotency-Key", requestKey).contentType(MediaType.APPLICATION_JSON)
                .content(input.toString());
    }

    private RequestBuilder cancel(String id) {
        return post(ORDERS + "/{id}/cancel", id);
    }

    private record Result(int status, JsonNode body) {
        void error(int expectedStatus, String code) {
            assertThat(status).isEqualTo(expectedStatus);
            assertThat(body.propertyNames()).containsExactlyInAnyOrder("code", "message");
            assertThat(body.get("code").asString()).isEqualTo(code);
            assertThat(body.get("message").asString()).isNotBlank();
        }
    }

    private Result send(RequestBuilder request) throws Exception {
        var response = mvc.perform(request).andReturn().getResponse();
        return new Result(response.getStatus(), JSON.readTree(response.getContentAsByteArray()));
    }

    private JsonNode success(RequestBuilder request, int status) throws Exception {
        var result = send(request);
        assertThat(result.status()).as(result.body().toString()).isEqualTo(status);
        return result.body();
    }

    private String createPending() throws Exception {
        return success(create(key), 201).get("orderId").asString();
    }

    private Instant assertStock(int quantity, long version) {
        var row = db.queryForMap("SELECT * FROM inventory WHERE product_id = ?", product);
        assertThat(row).containsEntry("available_quantity", quantity).containsEntry("version", version);
        return ((java.sql.Timestamp) row.get("updated_at")).toInstant();
    }

    // SPEC-002-AC1, SPEC-002-AC2, SPEC-002-AC3, SPEC-002-AC14
    @Test
    void createAndReadPendingOrderWithDefaultCurrency() throws Exception {
        db.update("UPDATE inventory SET available_quantity = 5, version = 7 WHERE product_id = ?", product);
        input.put("quantity", 2).remove("currency");
        var order = success(create(key), 201);
        var id = UUID.fromString(order.get("orderId").asString());
        assertThat(order.propertyNames()).containsExactlyInAnyOrderElementsOf(MOCK.get("orderPending").propertyNames());
        assertThat(order.get("productId").asString()).isEqualTo(product);
        assertThat(order.get("quantity").intValue()).isEqualTo(2);
        assertThat(order.get("totalAmount").longValue()).isEqualTo(2000);
        assertThat(order.get("currency").asString()).isEqualTo("GBP");
        assertThat(order.get("status").asString()).isEqualTo("PENDING");
        assertThat(Instant.parse(order.get("updatedAt").asString())).isEqualTo(Instant.parse(order.get("createdAt").asString()));
        assertThat(db.queryForObject("SELECT currency FROM orders WHERE id = ?", String.class, id)).isEqualTo("GBP");
        assertThat(assertStock(3, 8)).isAfter(Instant.parse("2000-01-01T00:00:00Z"));
        assertThat(success(get(ORDERS + "/{id}", id), 200)).isEqualTo(order);
    }

    // SPEC-002-AC4
    @Test
    void replayBeforeCheckingExhaustedStock() throws Exception {
        input.remove("currency");
        var order = success(create(key), 201);
        input.put("currency", "GBP");
        assertThat(success(create(key), 200)).isEqualTo(order);
        assertStock(0, 1);
    }

    // SPEC-002-AC5
    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "PAID"})
    void replayReadsCurrentOrder(String status) throws Exception {
        var id = createPending();
        if (status.equals("CANCELLED")) {
            success(cancel(id), 200);
        } else {
            db.update("UPDATE orders SET status = 'PAID', updated_at = clock_timestamp() WHERE id = ?", UUID.fromString(id));
        }
        var current = success(get(ORDERS + "/{id}", id), 200);
        assertThat(current.get("status").asString()).isEqualTo(status);
        assertThat(Instant.parse(current.get("updatedAt").asString())).isAfter(Instant.parse(current.get("createdAt").asString()));
        assertThat(success(create(key), 200)).isEqualTo(current);
    }

    // SPEC-002-AC6
    @Test
    void changedInputConflictsBeforeInventoryChecks() throws Exception {
        createPending();
        input.put("productId", "missing");
        send(create(key)).error(409, "IDEMPOTENCY_KEY_CONFLICT");
        input.put("productId", product).put("quantity", 2);
        send(create(key)).error(409, "IDEMPOTENCY_KEY_CONFLICT");
        input.put("quantity", 1).put("totalAmount", 3000);
        send(create(key)).error(409, "IDEMPOTENCY_KEY_CONFLICT");
        input.put("totalAmount", 2000).put("currency", "USD");
        send(create(key)).error(409, "IDEMPOTENCY_KEY_CONFLICT");
        assertStock(0, 1);
    }

    // SPEC-002-AC7
    @Test
    void invalidKeysAndBodiesAreRejectedEvenOnReplay() throws Exception {
        createPending();
        send(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(input.toString())).error(400, "INVALID_REQUEST");
        send(create("   ")).error(400, "INVALID_REQUEST");
        send(create("k".repeat(129))).error(400, "INVALID_REQUEST");
        input.put("quantity", 2147483648L);
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("quantity", 0);
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("quantity", 1.5);
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("quantity", "1");
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("quantity", 1).put("totalAmount", 0);
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("totalAmount", 2000).putNull("currency");
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("currency", "gbp");
        send(create(key)).error(400, "INVALID_REQUEST");
        input.put("currency", "GBP").put("extra", true);
        send(create(key)).error(400, "INVALID_REQUEST");
        input.remove("extra");
        input.put("productId", "p".repeat(65));
        send(create(key)).error(400, "INVALID_REQUEST");
        input.remove("productId");
        send(create(key)).error(400, "INVALID_REQUEST");
        assertStock(0, 1);
    }

    @Test
    void acceptsUpperBoundsAndExplicitCurrency() throws Exception {
        var longProduct = "📦".repeat(64);
        db.update("INSERT INTO inventory(product_id, available_quantity) VALUES (?, ?)", longProduct, Integer.MAX_VALUE);
        input.put("productId", longProduct).put("quantity", Integer.MAX_VALUE)
                .put("totalAmount", Long.MAX_VALUE).put("currency", "USD");
        var order = success(create("k".repeat(128)), 201);
        assertThat(order.get("productId").asString()).isEqualTo(longProduct);
        assertThat(order.get("quantity").intValue()).isEqualTo(Integer.MAX_VALUE);
        assertThat(order.get("totalAmount").longValue()).isEqualTo(Long.MAX_VALUE);
        assertThat(order.get("currency").asString()).isEqualTo("USD");
    }

    // SPEC-002-AC8, SPEC-002-AC9
    @Test
    void inventoryErrorsLeaveKeyAvailable() throws Exception {
        input.put("productId", "missing");
        send(create(key)).error(404, "INVENTORY_NOT_FOUND");
        input.put("productId", product).put("quantity", Integer.MAX_VALUE);
        send(create(key)).error(409, "INSUFFICIENT_STOCK");
        assertStock(1, 0);
        input.put("quantity", 1);
        createPending();
    }

    // SPEC-002-AC15, SPEC-002-AC16
    @Test
    void missingOrMalformedOrderId() throws Exception {
        var missing = UUID.randomUUID().toString();
        send(get(ORDERS + "/{id}", missing)).error(404, "ORDER_NOT_FOUND");
        send(cancel(missing)).error(404, "ORDER_NOT_FOUND");
        for (var id : List.of("invalid", "1-1-1-1-1")) {
            send(get(ORDERS + "/{id}", id)).error(400, "INVALID_REQUEST");
            send(cancel(id)).error(400, "INVALID_REQUEST");
        }
    }

    // SPEC-002-AC17, SPEC-002-AC18
    @Test
    void cancelRestoresReservedQuantity() throws Exception {
        db.update("UPDATE inventory SET available_quantity = 5 WHERE product_id = ?", product);
        input.put("quantity", 3);
        var id = createPending();
        var reservedAt = assertStock(2, 1);
        var cancelled = success(cancel(id), 200);
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(success(get(ORDERS + "/{id}", id), 200)).isEqualTo(cancelled);
        assertThat(assertStock(5, 2)).isAfter(reservedAt);
    }

    // SPEC-002-AC19
    @Test
    void restorationOverflowRollsBackCancellation() throws Exception {
        var order = success(create(key), 201);
        db.update("UPDATE inventory SET available_quantity = ? WHERE product_id = ?", Integer.MAX_VALUE, product);
        var before = assertStock(Integer.MAX_VALUE, 1);
        assertThatThrownBy(() -> send(cancel(order.get("orderId").asString())))
                .isInstanceOf(ServletException.class).hasRootCauseInstanceOf(ArithmeticException.class);
        assertThat(success(get(ORDERS + "/{id}", order.get("orderId").asString()), 200)).isEqualTo(order);
        assertThat(assertStock(Integer.MAX_VALUE, 1)).isEqualTo(before);
    }

    // SPEC-002-AC20
    @ParameterizedTest
    @ValueSource(strings = {"PAID", "CANCELLED", "EXPIRED"})
    void onlyPendingOrdersCanBeCancelled(String status) throws Exception {
        var id = createPending();
        db.update("UPDATE orders SET status = ? WHERE id = ?", status, UUID.fromString(id));
        send(cancel(id)).error(409, "ORDER_NOT_CANCELLABLE");
        assertStock(0, 1);
    }

    private List<Result> race(RequestBuilder first, RequestBuilder second) throws Exception {
        var start = new CyclicBarrier(2);
        var pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var a = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return send(first);
            });
            var b = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return send(second);
            });
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    // SPEC-002-AC10, SPEC-002-AC11
    @Test
    void differentKeysCompeteForLastUnit() throws Exception {
        var results = race(create(key), create(key + "-other"));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(201, 409);
        assertThat(results).anySatisfy(r -> r.error(409, "INSUFFICIENT_STOCK"));
        assertStock(0, 1);
    }

    // SPEC-002-AC12, SPEC-002-AC13
    @Test
    void concurrentIdenticalOrdersShareOneReservation() throws Exception {
        var results = race(create(key), create(key));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(201, 200);
        assertThat(results.getFirst().body()).isEqualTo(results.getLast().body());
        assertStock(0, 1);
    }

    // SPEC-002-AC21, SPEC-002-AC22
    @Test
    void concurrentCancellationsRestoreOnlyOnce() throws Exception {
        var id = createPending();
        var results = race(cancel(id), cancel(id));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(200, 409);
        assertThat(results).anySatisfy(r -> r.error(409, "ORDER_NOT_CANCELLABLE"));
        assertStock(1, 2);
    }

    @Test
    void concurrentInsertForAnotherProductRollsBackReservationBeforeReplay() throws Exception {
        var pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var blocked = transactions.execute(tx -> {
                db.update("INSERT INTO inventory(product_id, available_quantity) VALUES (?, 0)", key);
                db.update("""
                        INSERT INTO orders(id, idempotency_key, product_id, quantity, total_amount)
                        VALUES (gen_random_uuid(), ?, ?, 1, 2000)
                        """, key, key);
                var request = pool.submit(() -> send(create(key)));
                // 상대 요청이 유일 키 검사를 기다리는 순간까지 먼저 삽입한 주문의 커밋을 보류한다.
                await().pollInSameThread().atMost(Duration.ofSeconds(10)).until(() -> db.queryForObject("""
                        SELECT EXISTS (SELECT FROM pg_stat_activity
                            WHERE pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                        """, Boolean.class));
                return request;
            });
            blocked.get(20, TimeUnit.SECONDS).error(409, "IDEMPOTENCY_KEY_CONFLICT");
            assertStock(1, 0);
        } finally {
            pool.shutdownNow();
        }
    }
}
