package com.shopflow.inventory.event;

import com.shopflow.inventory.service.StockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventsListener {

    private final StockService stockService;
    private final ProcessedEventRepository processedEventRepository;

    @Transactional
    @KafkaListener(topics = "order-events", groupId = "inventory")
    public void onOrderEvent(OrderEvent event) {
        if (event.eventId() != null && processedEventRepository.existsById(event.eventId())) {
            log.info("Événement {} déjà traité (eventId={}), ignoré", event.type(), event.eventId());
            return;
        }

        if (event.lines() != null) {
            for (OrderLineEvent line : event.lines()) {
                if (event.type() == OrderEventType.CREATED) {
                    stockService.reserveStock(line.productId(), line.quantity());
                } else if (event.type() == OrderEventType.CANCELLED) {
                    stockService.releaseStock(line.productId(), line.quantity());
                }
            }
        }

        if (event.eventId() != null) {
            processedEventRepository.save(new ProcessedEvent(event.eventId()));
        }
    }
}