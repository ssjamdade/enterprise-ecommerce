package com.ecommerce.order.dto;

import com.ecommerce.order.entity.OrderEntity;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class OrderResponse {

    private Long id;
    private Long userId;
    private BigDecimal subtotalAmount;
    private BigDecimal discountAmount;
    private String couponCode;
    private BigDecimal totalAmount;
    private OrderEntity.OrderStatus status;
    private OrderEntity.PaymentStatus paymentStatus;
    private List<OrderItemResponse> items;

    private String shippingFullName;
    private String shippingPhone;
    private String shippingAddressLine;
    private String shippingCity;
    private String shippingState;
    private String shippingPincode;
    private String shippingCountry;

    private String trackingNumber;
    private String carrierName;
    private String cancellationReason;
    private LocalDateTime cancelledAt;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
    private LocalDateTime createdAt;
}
