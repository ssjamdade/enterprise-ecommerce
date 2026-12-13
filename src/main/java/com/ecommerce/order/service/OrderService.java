package com.ecommerce.order.service;

import com.ecommerce.order.dto.CancelOrderRequest;
import com.ecommerce.order.dto.CreateOrderRequest;
import com.ecommerce.order.dto.OrderResponse;
import com.ecommerce.order.dto.UpdateOrderStatusRequest;

import java.util.List;

public interface OrderService {

    OrderResponse createOrder(CreateOrderRequest request);

    OrderResponse getById(Long id);

    List<OrderResponse> getMyOrders();

    OrderResponse cancelOrder(Long id, CancelOrderRequest request);

    List<OrderResponse> getSellerOrders();

    OrderResponse updateOrderStatus(Long id, UpdateOrderStatusRequest request);

    List<OrderResponse> getAllOrders();

    OrderResponse confirmOrderPayment(Long id);

    int releaseExpiredUnpaidOrders();
}
