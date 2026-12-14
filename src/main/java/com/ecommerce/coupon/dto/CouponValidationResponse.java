package com.ecommerce.coupon.dto;

import com.ecommerce.coupon.entity.CouponEntity;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Builder
public class CouponValidationResponse {

    private Boolean valid;
    private String code;
    private String description;
    private CouponEntity.DiscountType discountType;
    private BigDecimal discountValue;
    private BigDecimal originalAmount;
    private BigDecimal discountAmount;
    private BigDecimal finalAmount;
    private String message;
}
