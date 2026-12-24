package com.joypeb.backend.payment;

import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.hikari.data-source-properties[socketTimeout]=15")
@AutoConfigureMockMvc
class PaymentApiTest {
    private static final String API = "/api/v1/payments";
    private static final JsonMapper JSON = new JsonMapper();
    private static final JsonNode MOCK = JSON.readTree(Path.of("../contracts/mocks/payments.v1.json").toFile());
    private static final long AMOUNT = 4_000_000_001L;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @MockitoSpyBean PaymentAuthorizer authorizer;
    @MockitoSpyBean PaymentRepository repository;

    private final UUID order = UUID.randomUUID();
    private final String key = order.toString();

    @BeforeEach
    void createOrder() {
        db.update("INSERT INTO inventory (product_id, available_quantity) VALUES (?, 7)", key);
        insertOrder(order);
    }

    private void insertOrder(UUID id) {
        db.update("""
                INSERT INTO orders (id, idempotency_key, product_id, quantity, total_amount, currency)
                VALUES (?, ?, ?, 3, ?, 'USD')
                """, id, id.toString(), key, AMOUNT);
    }

    private ResultActions create(String paymentKey, UUID orderId) throws Exception {
        return postBody(paymentKey, JSON.writeValueAsString(
                MOCK.get("createPaymentRequest").deepCopy().asObject().put("orderId", orderId.toString())));
    }

    private ResultActions postBody(String paymentKey, String body) throws Exception {
        var request = post(API).contentType(MediaType.APPLICATION_JSON).content(body);
        if (paymentKey != null) {
            request.header("Idempotency-Key", paymentKey);
        }
        return mvc.perform(request);
    }

    private void error(ResultActions response, String name) throws Exception {
        var expected = MOCK.get("errors").get(name);
        response.andExpect(status().is(expected.get("status").asInt()))
                .andExpect(jsonPath("$.code").value(expected.get("body").get("code").asString()))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    private void assertState(String orderStatus, int events, String... payments) {
        assertThat(db.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, order))
                .isEqualTo(orderStatus);
        assertThat(db.queryForList("SELECT status FROM payments WHERE order_id = ?", String.class, order))
                .containsExactlyInAnyOrder(payments);
        assertThat(db.queryForObject("""
                SELECT count(*) FROM outbox_events e JOIN payments p ON p.id = e.payment_id
                WHERE p.order_id = ?
                """, Integer.class, order)).isEqualTo(events);
        assertThat(db.queryForObject("SELECT available_quantity FROM inventory WHERE product_id = ?", Integer.class, key))
                .isEqualTo(7);
    }

    // SPEC-003-AC1, SPEC-003-AC2, SPEC-003-AC3, SPEC-003-AC10, SPEC-003-AC11, SPEC-003-AC19
    @Test
    void successMatchesStoredEventAndReplaysAfterPayment() throws Exception {
        String body = create(key, order).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.orderId").value(key))
                .andExpect(jsonPath("$.amount").value(AMOUNT))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JSON.readTree(body).get("paymentId").asString());
        mvc.perform(get(API + "/{id}", id)).andExpect(status().isOk()).andExpect(content().string(body));
        create(key, order).andExpect(status().isOk()).andExpect(content().string(body));
        error(create(key, UUID.randomUUID()), "idempotencyKeyConflict");
        verify(authorizer).authorize(any());
        assertState("PAID", 1, "SUCCEEDED");

        var row = db.queryForMap("""
                SELECT e.id, e.payload::text, p.order_id, p.amount, p.currency
                FROM outbox_events e JOIN payments p ON p.id = e.payment_id
                WHERE e.payment_id = ? AND e.status = 'PENDING' AND e.event_type = 'payment.succeeded'
                """, id);
        var payload = JSON.readTree((String) row.get("payload"));
        var schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(Files.readString(Path.of("../contracts/schema/payment-succeeded.v1.json")));
        assertThat(schema.validate(payload, ctx -> ctx.executionConfig(c -> c.formatAssertionsEnabled(true)))).isEmpty();
        assertThat(payload.get("eventId").asString()).isEqualTo(row.get("id").toString());
        assertThat(payload.get("paymentId").asString()).isEqualTo(id.toString());
        assertThat(payload.get("orderId").asString()).isEqualTo(row.get("order_id").toString()).isEqualTo(key);
        assertThat(payload.get("amount").asLong()).isEqualTo((long) row.get("amount")).isEqualTo(AMOUNT);
        assertThat(payload.get("currency").asString()).isEqualTo(row.get("currency")).isEqualTo("USD");
    }

    // SPEC-003-AC4, SPEC-003-AC5
    @Test
    void duplicateEventInsertRollsBackTheEntireAttempt() {
        doAnswer(call -> {
            call.callRealMethod();
            return call.callRealMethod();
        }).when(repository).insertEvent(any());
        assertThatThrownBy(() -> create(key, order)).rootCause().isInstanceOfSatisfying(SQLException.class,
                e -> assertThat(e.getSQLState()).isEqualTo("23505"));
        assertState("PENDING", 0);
    }

    // SPEC-003-AC6, SPEC-003-AC7, SPEC-003-AC8, SPEC-003-AC9
    @Test
    void failureIsFinalForItsKeyOnly() throws Exception {
        doReturn(false, true).when(authorizer).authorize(any());
        String failed = create(key, order).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED")).andReturn().getResponse().getContentAsString();
        create(key, order).andExpect(status().isOk()).andExpect(content().string(failed));
        verify(authorizer).authorize(any());
        assertState("PENDING", 0, "FAILED");
        create(key + "-retry", order).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertState("PAID", 1, "FAILED", "SUCCEEDED");
    }

    // SPEC-003-AC14
    @Test
    void invalidInputIsRejectedBeforeLookup() throws Exception {
        error(create(null, order), "invalidRequest");
        error(create("   ", order), "invalidRequest");
        error(create("a".repeat(129), order), "invalidRequest");
        for (String body : List.of("", "{", "null", "{}", "[]", "{\"orderId\":null}", "{\"orderId\":42}",
                "{\"orderId\":\"" + order + "\"} {}", "{\"orderId\":\"invalid\"}",
                "{\"orderId\":\"0-0-0-0-0\"}", "{\"orderId\":\"" + order + "\",\"amount\":1}")) {
            error(postBody(key, body), "invalidRequest");
        }
        error(mvc.perform(get(API + "/0-0-0-0-0")), "invalidRequest");
        verifyNoInteractions(repository, authorizer);
        String validKey = key + "a".repeat(128 - key.length());
        create(validKey, order).andExpect(status().isCreated());
    }

    // SPEC-003-AC15, SPEC-003-AC20
    @Test
    void missingOrderAndPaymentHaveDistinctErrors() throws Exception {
        error(create(key, UUID.randomUUID()), "orderNotFound");
        error(mvc.perform(get(API + "/{id}", UUID.randomUUID())), "paymentNotFound");
        verifyNoInteractions(authorizer);
    }

    // SPEC-003-AC16
    @ParameterizedTest
    @ValueSource(strings = {"PAID", "CANCELLED", "EXPIRED"})
    void onlyPendingOrdersArePayable(String state) throws Exception {
        db.update("UPDATE orders SET status = ? WHERE id = ?", state, order);
        error(create(key, order), "orderNotPayable");
        verifyNoInteractions(authorizer);
        assertState(state, 0);
    }

    private List<ResultActions> race(String secondKey, UUID secondOrder) throws Exception {
        var pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var first = pool.submit(() -> create(key, order));
            var second = pool.submit(() -> create(secondKey, secondOrder));
            var a = first.get(20, TimeUnit.SECONDS);
            var b = second.get(20, TimeUnit.SECONDS);
            return a.andReturn().getResponse().getStatus() == 201 ? List.of(a, b) : List.of(b, a);
        } finally {
            pool.shutdownNow();
        }
    }

    // SPEC-003-AC11, SPEC-003-AC12, SPEC-003-AC13
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void sameKeyResolvesAgainstTheWinningInput(boolean differentOrder) throws Exception {
        UUID other = differentOrder ? UUID.randomUUID() : order;
        if (differentOrder) {
            insertOrder(other);
        }
        var ready = new CyclicBarrier(2);
        doAnswer(call -> {
            ready.await(10, TimeUnit.SECONDS);
            return call.callRealMethod();
        }).when(repository).insertPending(any(), any());
        var responses = race(key, other);
        String winner = responses.getFirst().andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        if (differentOrder) {
            error(responses.getLast(), "idempotencyKeyConflict");
            assertThat(db.queryForList("SELECT status FROM orders WHERE id IN (?, ?)", String.class, order, other))
                    .containsExactlyInAnyOrder("PAID", "PENDING");
        } else {
            responses.getLast().andExpect(status().isOk()).andExpect(content().string(winner));
            assertState("PAID", 1, "SUCCEEDED");
        }
        verify(authorizer).authorize(any());
    }

    // SPEC-003-AC17, SPEC-003-AC18
    @Test
    void twoSuccessfulApprovalsCompeteForOneOrder() throws Exception {
        var ready = new CyclicBarrier(2);
        doAnswer(call -> {
            ready.await(10, TimeUnit.SECONDS);
            return true;
        }).when(authorizer).authorize(any());
        var responses = race(key + "-other", order);
        responses.getFirst().andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SUCCEEDED"));
        error(responses.getLast(), "orderNotPayable");
        verify(authorizer, times(2)).authorize(any());
        verify(repository, times(2)).markPaid(order);
        assertState("PAID", 1, "SUCCEEDED");
    }
}
