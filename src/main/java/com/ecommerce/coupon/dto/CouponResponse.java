package com.ecommerce.coupon.dto;

import com.ecommerce.coupon.entity.CouponEntity;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
public class CouponResponse {

    private Long id;
    private String code;
    private String description;
    private CouponEntity.DiscountType discountType;
    private BigDecimal discountValue;
    private BigDecimal maxDiscountAmount;
    private BigDecimal minOrderAmount;
    private Integer usageLimit;
    private Integer usedCount;
    private Integer perUserLimit;
    private LocalDateTime expiresAt;
    private Boolean active;
    private Boolean expired;
    private LocalDateTime createdAt;
}
