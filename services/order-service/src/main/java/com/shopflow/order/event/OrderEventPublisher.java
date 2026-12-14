package com.shopflow.order.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    public static final String TOPIC = "order-events";

    private final KafkaTemplate<String, OrderEvent> kafka;
    private final ApplicationEventPublisher eventPublisher;

    public void publishOrderEvent(OrderEvent event) {
        eventPublisher.publishEvent(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderEvent(OrderEvent event) {
        String key = String.valueOf(event.orderId());
        kafka.send(TOPIC, key, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Échec de publication Kafka de l'événement {} (orderId={}) sur {}",
                                event.type(), event.orderId(), TOPIC, ex);
                    } else {
                        log.info("Événement {} publié sur {} (orderId={}, partition={}, offset={})",
                                event.type(),
                                TOPIC,
                                event.orderId(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}