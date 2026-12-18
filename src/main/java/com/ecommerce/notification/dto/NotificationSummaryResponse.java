package com.ecommerce.notification.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationSummaryResponse {
    private long queuedCount;
    private long sentCount;
    private long failedCount;
    private long deadLetteredCount;
    private long brokerUnavailableCount;
    private List<NotificationLogResponse> recentLogs;
}
