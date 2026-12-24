package com.joypeb.backend.order;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.joypeb.backend.common.ApiException;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

import java.util.Set;

record CreateOrderRequest(String productId, int quantity, long totalAmount, String currency) {
    private static final Set<String> FIELDS = Set.of("productId", "quantity", "totalAmount", "currency");

    // 숫자 문자열과 소수의 자동 변환을 막고 통화 생략과 명시적 null을 구분한다.
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static CreateOrderRequest from(JsonNode body) {
        if (body == null || !body.isObject() || !FIELDS.containsAll(body.propertyNames())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "요청 값이 올바르지 않습니다.");
        }
        String product = body.path("productId").stringValue("");
        JsonNode quantity = body.path("quantity");
        JsonNode amount = body.path("totalAmount");
        String currency = body.has("currency") ? body.get("currency").stringValue("") : "GBP";
        if (product.isBlank() || product.codePointCount(0, product.length()) > 64 || product.indexOf('\0') >= 0
                || !quantity.isIntegralNumber() || !quantity.canConvertToInt() || quantity.intValue() < 1
                || !amount.isIntegralNumber() || !amount.canConvertToLong() || amount.longValue() < 1
                || !currency.matches("[A-Z]{3}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "요청 값이 올바르지 않습니다.");
        }
        return new CreateOrderRequest(product, quantity.intValue(), amount.longValue(), currency);
    }
}
