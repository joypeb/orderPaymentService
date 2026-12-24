package com.joypeb.backend.order;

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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
class OrderController {
    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    ResponseEntity<OrderResponse> create(@RequestHeader("Idempotency-Key") String key,
                                         @RequestBody CreateOrderRequest request) {
        var result = orders.create(IdempotencyKeyValidator.requireValid(key), request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.order());
    }

    @GetMapping("/{orderId}")
    OrderResponse get(@PathVariable String orderId) {
        return orders.get(parseId(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    OrderResponse cancel(@PathVariable String orderId) {
        return orders.cancel(parseId(orderId));
    }

    private UUID parseId(String value) {
        if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "주문 식별자 형식이 올바르지 않습니다.");
        }
        return UUID.fromString(value);
    }
}
