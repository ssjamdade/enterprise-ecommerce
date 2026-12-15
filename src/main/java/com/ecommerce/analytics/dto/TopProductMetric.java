package com.ecommerce.analytics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopProductMetric {
    private Long productId;
    private String productName;
    private String sku;
    private Long unitsSold;
    private BigDecimal revenue;
    private Integer currentStock;
    private BigDecimal averageRating;
}
