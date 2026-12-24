package com.joypeb.backend.order;

import com.joypeb.backend.common.ApiException;
import com.joypeb.backend.inventory.Inventory;
import com.joypeb.backend.inventory.InventoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Service
class OrderService {
    private final OrderRepository orders;
    private final InventoryRepository inventory;
    private final TransactionTemplate transactions;

    OrderService(OrderRepository orders, InventoryRepository inventory, TransactionTemplate transactions) {
        this.orders = orders;
        this.inventory = inventory;
        this.transactions = transactions;
    }

    record Creation(OrderResponse order, boolean created) {}

    Creation create(String key, CreateOrderRequest request) {
        Creation result = transactions.execute(tx -> {
            var existing = orders.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                return replay(existing.get(), request);
            }

            Inventory stock = lockInventory(request.productId());
            // 잠금을 기다리는 동안 같은 키의 주문이 마지막 재고를 예약했을 수 있다.
            existing = orders.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                return replay(existing.get(), request);
            }
            stock.reserve(request.quantity());
            UUID id = UUID.randomUUID();
            int inserted = orders.insert(id, key, request.productId(), request.quantity(),
                    request.totalAmount(), request.currency());
            if (inserted == 0) {
                // 다른 상품을 잠근 요청이 같은 키를 먼저 사용했다. 재고 예약을 롤백한다.
                tx.setRollbackOnly();
                return null;
            }
            return new Creation(get(id), true);
        });
        if (result != null) {
            return result;
        }
        return transactions.execute(tx -> replay(orders.findByIdempotencyKey(key).orElseThrow(), request));
    }

    private Creation replay(Order order, CreateOrderRequest request) {
        if (!order.productId.equals(request.productId()) || order.quantity != request.quantity()
                || order.totalAmount != request.totalAmount() || !order.currency.equals(request.currency())) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", "동일한 멱등 키에 다른 요청 입력이 전달되었습니다.");
        }
        return new Creation(order.response(), false);
    }

    private Inventory lockInventory(String productId) {
        return inventory.findByProductId(productId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "INVENTORY_NOT_FOUND", "상품 재고를 찾을 수 없습니다."));
    }

    @Transactional(readOnly = true)
    OrderResponse get(UUID id) {
        return orders.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "주문을 찾을 수 없습니다.")).response();
    }

    @Transactional
    OrderResponse cancel(UUID id) {
        int updated = orders.cancelPending(id);
        OrderResponse order = get(id);
        if (updated == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE", "현재 상태에서는 주문을 취소할 수 없습니다.");
        }
        lockInventory(order.productId()).restore(order.quantity());
        return order;
    }
}
