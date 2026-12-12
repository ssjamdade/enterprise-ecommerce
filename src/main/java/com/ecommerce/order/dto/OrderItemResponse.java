package com.ecommerce.order.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Builder
@Setter
public class OrderItemResponse {

    private Long productId;
    private String productName;
    private Long sellerId;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal subtotal;
}
