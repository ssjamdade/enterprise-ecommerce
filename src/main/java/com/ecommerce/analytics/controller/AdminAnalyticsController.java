package com.ecommerce.analytics.controller;

import com.ecommerce.analytics.dto.AdminAnalyticsResponse;
import com.ecommerce.analytics.service.AnalyticsService;
import com.ecommerce.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/analytics")
@RequiredArgsConstructor
public class AdminAnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping
    public ResponseEntity<ApiResponse<AdminAnalyticsResponse>> getAdminAnalytics() {
        return ResponseEntity.ok(
                ApiResponse.<AdminAnalyticsResponse>builder()
                        .success(true)
                        .message("Admin analytics fetched successfully.")
                        .data(analyticsService.getAdminAnalytics())
                        .build()
        );
    }
}
