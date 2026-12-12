package com.ecommerce.order.dto;

import com.ecommerce.order.entity.OrderEntity;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateOrderStatusRequest {

    @NotNull(message = "Order status is required.")
    private OrderEntity.OrderStatus status;

    @Size(max = 100, message = "Tracking number cannot exceed 100 characters.")
    private String trackingNumber;

    @Size(max = 100, message = "Carrier name cannot exceed 100 characters.")
    private String carrierName;

    @Size(max = 500, message = "Reason cannot exceed 500 characters.")
    private String reason;
}
