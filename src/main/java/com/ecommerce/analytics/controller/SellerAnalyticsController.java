package com.ecommerce.analytics.controller;

import com.ecommerce.analytics.dto.SellerAnalyticsResponse;
import com.ecommerce.analytics.service.AnalyticsService;
import com.ecommerce.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/analytics")
@RequiredArgsConstructor
public class SellerAnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping
    public ResponseEntity<ApiResponse<SellerAnalyticsResponse>> getSellerAnalytics() {
        return ResponseEntity.ok(
                ApiResponse.<SellerAnalyticsResponse>builder()
                        .success(true)
                        .message("Seller analytics fetched successfully.")
                        .data(analyticsService.getSellerAnalytics())
                        .build()
        );
    }
}
