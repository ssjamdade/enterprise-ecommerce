package com.ecommerce.notification.producer;

import com.ecommerce.notification.config.RabbitMqConfig;
import com.ecommerce.notification.event.EmailNotificationEvent;
import com.ecommerce.notification.event.PendingEmailDispatchEvent;
import com.ecommerce.notification.service.NotificationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final RabbitTemplate rabbitTemplate;
    private final NotificationLogService notificationLogService;

    /**
     * Publishes an internal Spring domain event that only dispatches to RabbitMQ
     * after the surrounding database transaction commits successfully.
     */
    public void queueAfterCommit(String routingKey, EmailNotificationEvent event) {
        if (event == null || event.getRecipientEmail() == null || event.getRecipientEmail().isBlank()) {
            return;
        }
        applicationEventPublisher.publishEvent(new PendingEmailDispatchEvent(routingKey, event));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAfterCommit(PendingEmailDispatchEvent pending) {
        dispatchNow(pending.routingKey(), pending.payload());
    }

    /**
     * Creates an audit log entry and immediately publishes the event to RabbitMQ.
     * Gracefully records BROKER_UNAVAILABLE if RabbitMQ is offline so core flows never fail.
     */
    public Long dispatchNow(String routingKey, EmailNotificationEvent event) {
        if (event == null || event.getRecipientEmail() == null || event.getRecipientEmail().isBlank()) {
            return null;
        }

        Long logId = notificationLogService.createQueuedLog(routingKey, event);
        event.setNotificationLogId(logId);

        try {
            rabbitTemplate.convertAndSend(RabbitMqConfig.EVENTS_EXCHANGE, routingKey, event);
            log.info("Queued {} email event (logId={}, routingKey={}, recipient={})",
                    event.getTemplateType(), logId, routingKey, event.getRecipientEmail());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ unavailable while publishing email event (logId={}, routingKey={}): {}",
                    logId, routingKey, ex.getMessage());
            notificationLogService.markBrokerUnavailable(logId, ex.getMessage());
        }
        return logId;
    }
}
