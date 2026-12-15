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
public class SellerAnalyticsResponse {
    private BigDecimal totalRevenue;
    private Long totalOrders;
    private Long pendingFulfillmentOrders;
    private Long shippedOrders;
    private Long deliveredOrders;
    private Long totalProducts;
    private Long activeProducts;
    private Long outOfStockCount;
    private Long lowStockCount;
    private BigDecimal averageProductRating;
    private List<DailyRevenuePoint> revenueTrend;
    private Map<String, Long> orderStatusBreakdown;
    private List<TopProductMetric> topSellingProducts;
    private List<LowStockProductMetric> lowStockAlerts;
}
