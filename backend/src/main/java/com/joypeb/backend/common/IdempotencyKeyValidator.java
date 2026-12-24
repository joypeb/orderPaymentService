package com.joypeb.backend.common;

import org.springframework.http.HttpStatus;

public final class IdempotencyKeyValidator {

    private static final int MAX_LENGTH = 128;

    private IdempotencyKeyValidator() {
    }

    public static String requireValid(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_LENGTH) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST",
                "Idempotency-Key 헤더는 공백이 아닌 1~128자 문자열이어야 합니다."
            );
        }
        return idempotencyKey;
    }
}
