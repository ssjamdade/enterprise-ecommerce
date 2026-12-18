package com.ecommerce.notification.service;

import com.ecommerce.notification.entity.NotificationLogEntity;
import com.ecommerce.notification.event.EmailNotificationEvent;
import com.ecommerce.notification.repository.NotificationLogRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NotificationLogService {

    private final NotificationLogRepo notificationLogRepo;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long createQueuedLog(String routingKey, EmailNotificationEvent event) {
        NotificationLogEntity logEntry = NotificationLogEntity.builder()
                .eventType(event.getTemplateType() != null ? event.getTemplateType().name() : "UNKNOWN")
                .recipientEmail(event.getRecipientEmail())
                .subject(event.getSubject())
                .referenceType(event.getReferenceType())
                .referenceId(event.getReferenceId())
                .routingKey(routingKey)
                .status("QUEUED")
                .attemptCount(0)
                .build();
        return notificationLogRepo.save(logEntry).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBrokerUnavailable(Long logId, String errorMessage) {
        if (logId == null) return;
        notificationLogRepo.findById(logId).ifPresent(entry -> {
            entry.setStatus("BROKER_UNAVAILABLE");
            entry.setErrorMessage(truncate(errorMessage));
            notificationLogRepo.save(entry);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(Long logId, String statusOverride) {
        if (logId == null) return;
        notificationLogRepo.findById(logId).ifPresent(entry -> {
            entry.setAttemptCount((entry.getAttemptCount() != null ? entry.getAttemptCount() : 0) + 1);
            entry.setStatus(statusOverride != null ? statusOverride : "SENT");
            entry.setErrorMessage(null);
            entry.setSentAt(LocalDateTime.now());
            notificationLogRepo.save(entry);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAttemptFailure(Long logId, String errorMessage) {
        if (logId == null) return;
        notificationLogRepo.findById(logId).ifPresent(entry -> {
            entry.setAttemptCount((entry.getAttemptCount() != null ? entry.getAttemptCount() : 0) + 1);
            entry.setStatus("FAILED");
            entry.setErrorMessage(truncate(errorMessage));
            notificationLogRepo.save(entry);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markDeadLettered(Long logId, String reason) {
        if (logId == null) return;
        notificationLogRepo.findById(logId).ifPresent(entry -> {
            entry.setStatus("DEAD_LETTERED");
            if (reason != null && !reason.isBlank()) {
                entry.setErrorMessage(truncate(reason));
            }
            notificationLogRepo.save(entry);
        });
    }

    private String truncate(String text) {
        if (text == null) return null;
        return text.length() > 1500 ? text.substring(0, 1500) : text;
    }
}
