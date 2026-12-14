package com.shopflow.order.event;

import com.shopflow.order.model.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderEvent(
        UUID eventId,
        OrderEventType type,
        Long orderId,
        String customerId,
        BigDecimal total,
        List<OrderLineEvent> lines,
        Instant occurredAt
) {
    public static OrderEvent from(Order order, OrderEventType type) {
        List<OrderLineEvent> eventLines = order.getLines().stream()
                .map(line -> new OrderLineEvent(line.getProductId(), line.getQuantity()))
                .toList();

        return new OrderEvent(
                UUID.randomUUID(),
                type,
                order.getId(),
                order.getCustomerId(),
                order.getTotal(),
                eventLines,
                Instant.now()
        );
    }
}