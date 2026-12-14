package com.ecommerce.coupon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ValidateCouponRequest {

    @NotBlank(message = "Coupon code is required.")
    private String code;

    @Positive(message = "Order amount must be greater than zero.")
    private BigDecimal orderAmount;
}
