package com.ecommerce.notification.event;

public record PendingEmailDispatchEvent(
        String routingKey,
        EmailNotificationEvent payload
) {
}
