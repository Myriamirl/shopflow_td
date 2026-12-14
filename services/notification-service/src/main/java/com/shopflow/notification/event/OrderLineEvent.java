package com.shopflow.notification.event;

public record OrderLineEvent(Long productId, int quantity) {
}