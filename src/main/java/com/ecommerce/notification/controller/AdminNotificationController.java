package com.ecommerce.notification.controller;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.common.response.ApiResponse;
import com.ecommerce.notification.config.RabbitMqConfig;
import com.ecommerce.notification.dto.NotificationLogResponse;
import com.ecommerce.notification.dto.NotificationSummaryResponse;
import com.ecommerce.notification.dto.TestEmailRequest;
import com.ecommerce.notification.entity.NotificationLogEntity;
import com.ecommerce.notification.event.EmailNotificationEvent;
import com.ecommerce.notification.event.EmailTemplateType;
import com.ecommerce.notification.producer.NotificationPublisher;
import com.ecommerce.notification.repository.NotificationLogRepo;
import com.ecommerce.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/notifications")
@RequiredArgsConstructor
public class AdminNotificationController {

    private final NotificationLogRepo notificationLogRepo;
    private final NotificationPublisher notificationPublisher;
    private final SecurityUtils securityUtils;

    @GetMapping
    public ResponseEntity<ApiResponse<NotificationSummaryResponse>> getNotificationLogs() {
        List<NotificationLogResponse> logs = notificationLogRepo.findTop50ByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();

        NotificationSummaryResponse summary = NotificationSummaryResponse.builder()
                .queuedCount(notificationLogRepo.countByStatus("QUEUED"))
                .sentCount(notificationLogRepo.countByStatus("SENT"))
                .failedCount(notificationLogRepo.countByStatus("FAILED"))
                .deadLetteredCount(notificationLogRepo.countByStatus("DEAD_LETTERED"))
                .brokerUnavailableCount(notificationLogRepo.countByStatus("BROKER_UNAVAILABLE"))
                .recentLogs(logs)
                .build();

        return ResponseEntity.ok(
                ApiResponse.<NotificationSummaryResponse>builder()
                        .success(true)
                        .message("Notification logs fetched successfully.")
                        .data(summary)
                        .build()
        );
    }

    @PostMapping("/test")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendTestEmail(
            @Valid @RequestBody(required = false) TestEmailRequest request
    ) {
        UserEntity admin = securityUtils.getCurrentUser();
        String recipient = (request != null && request.getRecipientEmail() != null && !request.getRecipientEmail().isBlank())
                ? request.getRecipientEmail().trim()
                : admin.getEmail();

        EmailNotificationEvent event = EmailNotificationEvent.builder()
                .templateType(EmailTemplateType.TEST_EMAIL)
                .recipientEmail(recipient)
                .recipientName(admin.getFirstName())
                .subject("RabbitMQ Test Email - Enterprise E-Commerce")
                .referenceType("TEST")
                .referenceId(admin.getId())
                .build();

        Long logId = notificationPublisher.dispatchNow(RabbitMqConfig.RK_ORDER_CONFIRMED, event);

        return ResponseEntity.ok(
                ApiResponse.<Map<String, Object>>builder()
                        .success(true)
                        .message("Test email queued via RabbitMQ.")
                        .data(Map.of(
                                "message", "Test email queued via RabbitMQ.",
                                "logId", logId != null ? logId : -1,
                                "recipient", recipient
                        ))
                        .build()
        );
    }

    private NotificationLogResponse toResponse(NotificationLogEntity e) {
        return NotificationLogResponse.builder()
                .id(e.getId())
                .eventType(e.getEventType())
                .recipientEmail(e.getRecipientEmail())
                .subject(e.getSubject())
                .referenceType(e.getReferenceType())
                .referenceId(e.getReferenceId())
                .routingKey(e.getRoutingKey())
                .status(e.getStatus())
                .errorMessage(e.getErrorMessage())
                .attemptCount(e.getAttemptCount())
                .createdAt(e.getCreatedAt())
                .sentAt(e.getSentAt())
                .build();
    }
}
