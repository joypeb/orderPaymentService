package com.joypeb.backend.payment;

import com.joypeb.backend.common.ApiException;
import com.joypeb.backend.common.IdempotencyKeyValidator;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
class PaymentController {
    private final PaymentService service;

    PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<Payment> create(@RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
        IdempotencyKeyValidator.requireValid(key);
        if (body == null || !body.isObject() || body.size() != 1 || !body.path("orderId").isString()) {
            throw invalidRequest();
        }
        var result = service.create(key, uuid(body.get("orderId").asString()));
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.payment());
    }

    @GetMapping("/{paymentId}")
    Payment get(@PathVariable String paymentId) {
        return service.get(uuid(paymentId));
    }

    private UUID uuid(String value) {
        if (!value.matches("(?i)[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")) {
            throw invalidRequest();
        }
        return UUID.fromString(value);
    }

    private ApiException invalidRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "요청 값이 올바르지 않습니다.");
    }
}
