package com.ecommerce.order.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateOrderRequest {

    @NotNull
    private Long addressId;

    @Size(max = 50, message = "Coupon code cannot exceed 50 characters.")
    private String couponCode;
}
