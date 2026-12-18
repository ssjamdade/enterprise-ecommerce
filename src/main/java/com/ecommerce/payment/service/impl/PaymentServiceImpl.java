package com.ecommerce.payment.service.impl;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.cart.repository.CartRepo;
import com.ecommerce.common.exception.BadRequestException;
import com.ecommerce.common.exception.ResourceNotFoundException;
import com.ecommerce.mapper.PaymentMapper;
import com.ecommerce.notification.service.DomainNotificationService;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.order.entity.OrderItemEntity;
import com.ecommerce.order.repo.OrderRepo;
import com.ecommerce.payment.dto.PaymentResponse;
import com.ecommerce.payment.dto.VerifyPaymentRequest;
import com.ecommerce.payment.entity.PaymentEntity;
import com.ecommerce.payment.repository.PaymentRepo;
import com.ecommerce.payment.service.PaymentService;
import com.ecommerce.product.entity.InventoryEntity;
import com.ecommerce.product.repository.InventoryRepo;
import com.ecommerce.security.SecurityUtils;
import com.ecommerce.security.config.RazorpayConfig;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final OrderRepo orderRepo;
    private final PaymentRepo paymentRepo;
    private final SecurityUtils securityUtils;
    private final RazorpayClient razorpayClient;
    private final InventoryRepo inventoryRepo;
    private final PaymentMapper paymentMapper;
    private final CartRepo cartRepo;
    private final DomainNotificationService domainNotificationService;

    @Value("${razorpay.key-id}")
    private String razorpayKeyId;

    @Value("${razorpay.key-secret}")
    private String razorpayKeySecret;

    @Value("${razorpay.webhook-secret}")
    private String webhookSecret;

    @Override
    @Transactional
    public PaymentResponse createPayment(Long orderId) {

        OrderEntity order = orderRepo.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Order not found."));

        UserEntity user = securityUtils.getCurrentUser();

        if (!order.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot pay for this order.");
        }

        if (order.getPaymentStatus() == OrderEntity.PaymentStatus.PAID) {
            throw new BadRequestException("Order is already paid.");
        }

        if (razorpayKeyId == null || razorpayKeyId.isBlank()
                || razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
            throw new BadRequestException("Razorpay credentials are not configured on the server.");
        }

        long amountInPaise = order.getTotalAmount()
                .multiply(BigDecimal.valueOf(100))
                .longValue();
        if (amountInPaise < 100) {
            throw new BadRequestException("Order amount must be at least ₹1.00 for Razorpay payment.");
        }

        PaymentEntity payment = paymentRepo.findByOrderId(orderId)
                .orElseGet(() -> PaymentEntity.builder()
                        .order(order)
                        .amount(order.getTotalAmount())
                        .currency("INR")
                        .status(PaymentEntity.PaymentStatus.PENDING)
                        .build());

        if (payment.getRazorpayOrderId() != null
                && !payment.getRazorpayOrderId().isBlank()
                && payment.getStatus() == PaymentEntity.PaymentStatus.PENDING
                && payment.getAmount().compareTo(order.getTotalAmount()) == 0) {
            return PaymentResponse.builder()
                    .paymentId(payment.getId())
                    .razorpayOrderId(payment.getRazorpayOrderId())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .razorpayKeyId(razorpayKeyId.trim())
                    .build();
        }

        try {
            JSONObject options = new JSONObject();
            options.put("amount", amountInPaise);
            options.put("currency", "INR");
            options.put("receipt", "order_" + order.getId());

            Order razorpayOrder = razorpayClient.orders.create(options);

            payment.setRazorpayOrderId(razorpayOrder.get("id"));
            paymentRepo.save(payment);

            return PaymentResponse.builder()
                    .paymentId(payment.getId())
                    .razorpayOrderId(payment.getRazorpayOrderId())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .razorpayKeyId(razorpayKeyId.trim())
                    .build();

        } catch (RazorpayException e) {
            log.error("Razorpay order creation failed for orderId={} (amountInPaise={}): {}",
                    orderId, amountInPaise, e.getMessage(), e);
            throw new BadRequestException("Unable to create Razorpay order: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public PaymentResponse verifyPayment(VerifyPaymentRequest request) {

        PaymentEntity payment = paymentRepo
                .findByRazorpayOrderId(request.getRazorpayOrderId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Payment not found."));

        if (payment.getStatus() == PaymentEntity.PaymentStatus.PAID) {
            return paymentMapper.toResponse(payment);
        }

        UserEntity user = securityUtils.getCurrentUser();

        if (!payment.getOrder().getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot verify this payment.");
        }

        try {
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", payment.getRazorpayOrderId());
            options.put("razorpay_payment_id", request.getRazorpayPaymentId());
            options.put("razorpay_signature", request.getRazorpaySignature());

            boolean valid = Utils.verifyPaymentSignature(
                    options,
                    razorpayKeySecret
            );

            if (!valid) {
                payment.setStatus(PaymentEntity.PaymentStatus.FAILED);
                paymentRepo.save(payment);

                throw new BadRequestException("Invalid payment signature.");
            }

            payment.setRazorpayPaymentId(request.getRazorpayPaymentId());
            payment.setRazorpaySignature(request.getRazorpaySignature());
            payment.setStatus(PaymentEntity.PaymentStatus.PAID);

            OrderEntity order = payment.getOrder();
            order.setPaymentStatus(OrderEntity.PaymentStatus.PAID);
            order.setStatus(OrderEntity.OrderStatus.CONFIRMED);

            List<InventoryEntity> updatedInventories = finalizeInventory(order);
            clearUserCart(order);

            paymentRepo.save(payment);
            orderRepo.save(order);

            domainNotificationService.notifyOrderConfirmedAndCheckLowStock(order, updatedInventories);

            return paymentMapper.toResponse(payment);

        } catch (RazorpayException e) {
            throw new BadRequestException("Payment verification failed.");
        }
    }

    @Override
    @Transactional
    public void handleWebhook(
            String payload,
            String signature,
            String eventId) {

        try {

            Utils.verifyWebhookSignature(
                    payload,
                    signature,
                    webhookSecret
            );

        } catch (RazorpayException e) {
            throw new BadRequestException("Invalid Razorpay webhook signature.");
        }

        JSONObject event = new JSONObject(payload);

        String eventType = event.getString("event");

        switch (eventType) {

            case "payment.captured":
            case "order.paid":
                handlePaymentCaptured(event);
                break;

            case "payment.failed":
                handlePaymentFailed(event);
                break;

            default:
                // Ignore events that our application doesn't need.
                break;
        }
    }

    private void handlePaymentCaptured(JSONObject event) {

        JSONObject paymentEntity =
                event.getJSONObject("payload")
                        .getJSONObject("payment")
                        .getJSONObject("entity");

        String razorpayOrderId =
                paymentEntity.getString("order_id");

        String razorpayPaymentId =
                paymentEntity.getString("id");

        PaymentEntity payment = paymentRepo
                .findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Payment not found."));

        // Idempotency
        if (payment.getStatus() == PaymentEntity.PaymentStatus.PAID) {
            return;
        }

        payment.setRazorpayPaymentId(razorpayPaymentId);
        payment.setStatus(PaymentEntity.PaymentStatus.PAID);

        OrderEntity order = payment.getOrder();

        order.setPaymentStatus(OrderEntity.PaymentStatus.PAID);
        order.setStatus(OrderEntity.OrderStatus.CONFIRMED);

        List<InventoryEntity> updatedInventories = finalizeInventory(order);
        clearUserCart(order);

        paymentRepo.save(payment);
        orderRepo.save(order);

        domainNotificationService.notifyOrderConfirmedAndCheckLowStock(order, updatedInventories);
    }

    private void handlePaymentFailed(JSONObject event) {

        JSONObject paymentEntity =
                event.getJSONObject("payload")
                        .getJSONObject("payment")
                        .getJSONObject("entity");

        String razorpayOrderId =
                paymentEntity.getString("order_id");

        PaymentEntity payment = paymentRepo
                .findByRazorpayOrderId(razorpayOrderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Payment not found."));

        if (payment.getStatus() == PaymentEntity.PaymentStatus.PAID) {
            return;
        }

        payment.setStatus(PaymentEntity.PaymentStatus.FAILED);

        OrderEntity order = payment.getOrder();

        order.setPaymentStatus(OrderEntity.PaymentStatus.FAILED);
        order.setStatus(OrderEntity.OrderStatus.CANCELLED);

        releaseInventory(order);

        paymentRepo.save(payment);
        orderRepo.save(order);

        domainNotificationService.notifyOrderStatusChange(order);
    }

    private void releaseInventory(OrderEntity order) {

        for (OrderItemEntity item : order.getItems()) {

            InventoryEntity inventory = inventoryRepo
                    .findByProductIdForUpdate(item.getProduct().getId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException("Inventory not found."));

            inventory.setReservedQuantity(
                    inventory.getReservedQuantity() - item.getQuantity()
            );

            inventoryRepo.save(inventory);
        }
    }

    private List<InventoryEntity> finalizeInventory(OrderEntity order) {
        List<InventoryEntity> updated = new ArrayList<>();

        for (OrderItemEntity item : order.getItems()) {

            InventoryEntity inventory = inventoryRepo
                    .findByProductIdForUpdate(item.getProduct().getId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException("Inventory not found."));

            int quantity = item.getQuantity();

            inventory.setQuantity(
                    inventory.getQuantity() - quantity
            );

            inventory.setReservedQuantity(
                    inventory.getReservedQuantity() - quantity
            );

            updated.add(inventoryRepo.save(inventory));
        }
        return updated;
    }

    private void clearUserCart(OrderEntity order) {
        if (order.getUser() == null) {
            return;
        }
        cartRepo.findByUserId(order.getUser().getId()).ifPresent(cart -> {
            cart.getItems().clear();
            cartRepo.save(cart);
        });
    }
}
