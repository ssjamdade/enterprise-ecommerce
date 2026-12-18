package com.ecommerce.notification.consumer;

import com.ecommerce.notification.config.RabbitMqConfig;
import com.ecommerce.notification.event.EmailNotificationEvent;
import com.ecommerce.notification.service.EmailService;
import com.ecommerce.notification.service.NotificationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailNotificationConsumer {

    private final EmailService emailService;
    private final NotificationLogService notificationLogService;

    @RabbitListener(queues = RabbitMqConfig.ORDER_EMAIL_QUEUE)
    public void handleOrderEmail(EmailNotificationEvent event) {
        emailService.processAndSend(event);
    }

    @RabbitListener(queues = RabbitMqConfig.KYC_EMAIL_QUEUE)
    public void handleKycEmail(EmailNotificationEvent event) {
        emailService.processAndSend(event);
    }

    @RabbitListener(queues = RabbitMqConfig.STOCK_EMAIL_QUEUE)
    public void handleStockEmail(EmailNotificationEvent event) {
        emailService.processAndSend(event);
    }

    @RabbitListener(queues = RabbitMqConfig.EMAIL_DLQ)
    public void handleDeadLetteredEmail(EmailNotificationEvent event) {
        log.error("Notification entered Dead Letter Queue after retries exhausted: logId={}, template={}, recipient={}",
                event != null ? event.getNotificationLogId() : null,
                event != null ? event.getTemplateType() : null,
                event != null ? event.getRecipientEmail() : null);
        if (event != null && event.getNotificationLogId() != null) {
            notificationLogService.markDeadLettered(
                    event.getNotificationLogId(),
                    "Moved to Dead Letter Queue (ecommerce.email.dlq) after max retry attempts."
            );
        }
    }
}
