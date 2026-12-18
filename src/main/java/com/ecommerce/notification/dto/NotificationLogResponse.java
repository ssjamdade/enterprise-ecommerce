package com.ecommerce.notification.dto;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationLogResponse {
    private Long id;
    private String eventType;
    private String recipientEmail;
    private String subject;
    private String referenceType;
    private Long referenceId;
    private String routingKey;
    private String status;
    private String errorMessage;
    private Integer attemptCount;
    private LocalDateTime createdAt;
    private LocalDateTime sentAt;
}
