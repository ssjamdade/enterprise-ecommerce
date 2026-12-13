package com.ecommerce.order.controller;

import com.ecommerce.common.response.ApiResponse;
import com.ecommerce.order.dto.OrderResponse;
import com.ecommerce.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getAllOrders() {
        return ResponseEntity.ok(
                ApiResponse.<List<OrderResponse>>builder()
                        .success(true)
                        .message("All orders fetched successfully.")
                        .data(orderService.getAllOrders())
                        .build()
        );
    }

    @PostMapping("/{id}/confirm-payment")
    public ResponseEntity<ApiResponse<OrderResponse>> confirmOrderPayment(@PathVariable Long id) {
        return ResponseEntity.ok(
                ApiResponse.<OrderResponse>builder()
                        .success(true)
                        .message("Order payment confirmed successfully.")
                        .data(orderService.confirmOrderPayment(id))
                        .build()
        );
    }
}
