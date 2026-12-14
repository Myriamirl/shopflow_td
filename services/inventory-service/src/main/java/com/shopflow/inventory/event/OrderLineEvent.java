package com.shopflow.inventory.event;

public record OrderLineEvent(Long productId, int quantity) {
}
