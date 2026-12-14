package com.shopflow.order.event;

public record OrderLineEvent(Long productId, int quantity) {
}