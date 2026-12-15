package com.ecommerce.analytics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAnalyticsResponse {
    private BigDecimal totalGmv;
    private BigDecimal totalDiscountsGiven;
    private Long totalOrders;
    private Long paidOrders;
    private Long cancelledOrders;
    private Long totalUsers;
    private Long approvedSellers;
    private Long pendingKycCount;
    private Long actionRequiredKycCount;
    private Long totalProducts;
    private Long activeProducts;
    private Long lowStockCount;
    private Long outOfStockCount;
    private Long activeCouponsCount;
    private List<DailyRevenuePoint> revenueTrend;
    private Map<String, Long> orderStatusBreakdown;
    private List<TopProductMetric> topSellingProducts;
    private List<LowStockProductMetric> lowStockAlerts;
}
