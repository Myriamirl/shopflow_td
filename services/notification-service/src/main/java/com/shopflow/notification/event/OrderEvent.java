package com.shopflow.notification.event;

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
}