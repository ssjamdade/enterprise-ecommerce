package com.ecommerce.order.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CancelOrderRequest {

    @Size(max = 500, message = "Cancellation reason cannot exceed 500 characters.")
    private String reason;
}
