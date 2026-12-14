package com.shopflow.notification.event;

import com.shopflow.notification.dto.NotificationRequest;
import com.shopflow.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventsListener {

    private final NotificationService notificationService;

    @KafkaListener(topics = "order-events", groupId = "notification")
    public void onOrderEvent(OrderEvent event) {
        String to = event.customerId() + "@shopflow.example";
        String subject;
        String body;

        if (event.type() == OrderEventType.CREATED) {
            subject = "Commande #" + event.orderId() + " reçue";
            body = "Bonjour, votre commande #" + event.orderId()
                    + " d'un montant de " + event.total() + " EUR a bien été reçue.";
        } else {
            subject = "Commande #" + event.orderId() + " annulée";
            body = "Bonjour, votre commande #" + event.orderId() + " a bien été annulée.";
        }

        log.info("Réception événement {} pour commande {} -> envoi e-mail à {}",
                event.type(), event.orderId(), to);
        notificationService.send(new NotificationRequest(to, subject, body));
    }
}