package com.joypeb.backend.payment;

import com.joypeb.backend.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

@Service
class PaymentService {
    record Result(Payment payment, boolean created) {}

    private final PaymentRepository repository;
    private final PaymentAuthorizer authorizer;
    private final TransactionTemplate transactions;

    PaymentService(PaymentRepository repository, PaymentAuthorizer authorizer, TransactionTemplate transactions) {
        this.repository = repository;
        this.authorizer = authorizer;
        this.transactions = transactions;
    }

    Payment get(UUID paymentId) {
        return repository.findById(paymentId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "결제를 찾을 수 없습니다."));
    }

    Result create(String key, UUID orderId) {
        var existing = repository.findByKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), orderId);
        }

        Optional<Payment> created = transactions.execute(tx -> {
            var pending = repository.insertPending(key, orderId);
            if (pending.isEmpty()) {
                tx.setRollbackOnly();
            }
            return pending.map(this::authorize);
        });
        if (created.isPresent()) {
            return new Result(created.get(), true);
        }

        // 최초 키 조회와 삽입 사이에 다른 요청이 주문까지 PAID로 바꿀 수 있다.
        var winner = repository.findByKey(key);
        if (winner.isPresent()) {
            return replay(winner.get(), orderId);
        }
        if (!repository.orderExists(orderId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "주문을 찾을 수 없습니다.");
        }
        throw notPayable();
    }

    private Payment authorize(Payment payment) {
        if (!authorizer.authorize(payment)) {
            return repository.finish(payment.paymentId(), "FAILED");
        }
        if (!repository.markPaid(payment.orderId())) {
            throw notPayable();
        }
        Payment success = repository.finish(payment.paymentId(), "SUCCEEDED");
        repository.insertEvent(success.paymentId());
        return success;
    }

    private Result replay(Payment payment, UUID orderId) {
        if (!payment.orderId().equals(orderId)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
                    "동일한 멱등 키에 다른 요청 입력이 전달되었습니다.");
        }
        return new Result(payment, false);
    }

    private ApiException notPayable() {
        return new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "결제할 수 없는 주문 상태입니다.");
    }
}
