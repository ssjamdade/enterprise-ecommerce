package com.ecommerce.coupon.dto;

import com.ecommerce.coupon.entity.CouponEntity;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class CreateCouponRequest {

    @NotBlank(message = "Coupon code is required.")
    @Size(max = 50, message = "Coupon code cannot exceed 50 characters.")
    private String code;

    @Size(max = 255, message = "Description cannot exceed 255 characters.")
    private String description;

    @NotNull(message = "Discount type is required.")
    private CouponEntity.DiscountType discountType;

    @NotNull(message = "Discount value is required.")
    @Positive(message = "Discount value must be greater than zero.")
    private BigDecimal discountValue;

    @Positive(message = "Max discount amount must be greater than zero.")
    private BigDecimal maxDiscountAmount;

    @PositiveOrZero(message = "Minimum order amount cannot be negative.")
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Positive(message = "Usage limit must be at least 1.")
    private Integer usageLimit;

    @Positive(message = "Per-user limit must be at least 1.")
    private Integer perUserLimit = 1;

    private LocalDateTime expiresAt;

    private Boolean active = true;
}
