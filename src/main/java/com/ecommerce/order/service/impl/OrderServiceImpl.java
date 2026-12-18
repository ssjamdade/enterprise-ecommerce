package com.ecommerce.order.service.impl;

import com.ecommerce.address.entity.AddressEntity;
import com.ecommerce.address.repository.AddressRepo;
import com.ecommerce.auth.entity.RoleEntity;
import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.cart.entity.CartEntity;
import com.ecommerce.cart.entity.CartItemEntity;
import com.ecommerce.cart.repository.CartRepo;
import com.ecommerce.common.exception.BadRequestException;
import com.ecommerce.common.exception.ResourceNotFoundException;
import com.ecommerce.common.exception.UnauthorizedException;
import com.ecommerce.coupon.service.CouponService;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.notification.service.DomainNotificationService;
import com.ecommerce.order.dto.CancelOrderRequest;
import com.ecommerce.order.dto.CreateOrderRequest;
import com.ecommerce.order.dto.OrderResponse;
import com.ecommerce.order.dto.UpdateOrderStatusRequest;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.order.entity.OrderItemEntity;
import com.ecommerce.order.repo.OrderRepo;
import com.ecommerce.order.service.OrderService;
import com.ecommerce.payment.entity.PaymentEntity;
import com.ecommerce.payment.repository.PaymentRepo;
import com.ecommerce.product.entity.InventoryEntity;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.product.repository.InventoryRepo;
import com.ecommerce.security.SecurityUtils;
import com.ecommerce.seller.service.SellerKycService;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderMapper orderMapper;
    private final DomainNotificationService domainNotificationService;
    private final SecurityUtils securityUtils;
    private final CartRepo cartRepo;
    private final InventoryRepo inventoryRepo;
    private final OrderRepo orderRepo;
    private final AddressRepo addressRepo;
    private final PaymentRepo paymentRepo;
    private final SellerKycService sellerKycService;
    private final RazorpayClient razorpayClient;
    private final CouponService couponService;

    @Override
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {

        UserEntity user = securityUtils.getCurrentUser();

        AddressEntity address = addressRepo
                .findByIdAndUserId(request.getAddressId(), user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Address not found."));

        CartEntity cart = cartRepo.findByUserId(user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Cart not found."));

        if (cart.getItems().isEmpty()) {
            throw new BadRequestException("Cart is empty.");
        }

        OrderEntity order = OrderEntity.builder()
                .user(user)
                .shippingFullName(address.getFullName())
                .shippingPhone(address.getPhone())
                .shippingAddressLine(address.getAddressLine())
                .shippingCity(address.getCity())
                .shippingState(address.getState())
                .shippingPincode(address.getPincode())
                .shippingCountry(address.getCountry())
                .status(OrderEntity.OrderStatus.PENDING)
                .paymentStatus(OrderEntity.PaymentStatus.PENDING)
                .subtotalAmount(BigDecimal.ZERO)
                .discountAmount(BigDecimal.ZERO)
                .totalAmount(BigDecimal.ZERO)
                .build();

        BigDecimal total = BigDecimal.ZERO;

        for (CartItemEntity cartItem : cart.getItems()) {

            ProductEntity product = cartItem.getProduct();

            InventoryEntity inventory = inventoryRepo
                    .findByProductIdForUpdate(product.getId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Inventory not found for product: " + product.getId()));

            int availableQuantity =
                    inventory.getQuantity() - inventory.getReservedQuantity();

            if (availableQuantity < cartItem.getQuantity()) {
                throw new BadRequestException(
                        "Insufficient stock for product: " + product.getName());
            }

            inventory.setReservedQuantity(
                    inventory.getReservedQuantity() + cartItem.getQuantity()
            );

            BigDecimal price = product.getPrice();

            BigDecimal subtotal = price.multiply(
                    BigDecimal.valueOf(cartItem.getQuantity())
            );

            OrderItemEntity orderItem = OrderItemEntity.builder()
                    .order(order)
                    .product(product)
                    .productName(product.getName())
                    .price(price)
                    .quantity(cartItem.getQuantity())
                    .subtotal(subtotal)
                    .build();

            order.getItems().add(orderItem);

            total = total.add(subtotal);
        }

        order.setSubtotalAmount(total);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalAmount(total);

        order = orderRepo.save(order);

        if (request.getCouponCode() != null && !request.getCouponCode().isBlank()) {
            BigDecimal discount = couponService.redeemCouponForOrder(
                    request.getCouponCode(),
                    user,
                    order,
                    total
            );
            order.setCouponCode(request.getCouponCode().trim().toUpperCase());
            order.setDiscountAmount(discount);
            order.setTotalAmount(total.subtract(discount).max(BigDecimal.ZERO));
            order = orderRepo.save(order);
        }

        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getById(Long id) {

        UserEntity user = securityUtils.getCurrentUser();

        OrderEntity order = orderRepo
                .findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Order not found."));

        boolean isAdmin = hasRole(user, RoleEntity.Role.ROLE_ADMIN);
        boolean isSellerOfOrder = isSellerInOrder(user, order);

        if (!isAdmin && !isSellerOfOrder && !order.getUser().getId().equals(user.getId())) {
            throw new BadRequestException("You cannot access this order.");
        }

        return orderMapper.toResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders() {

        UserEntity user = securityUtils.getCurrentUser();

        return orderRepo
                .findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(orderMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(Long id, CancelOrderRequest request) {

        UserEntity user = securityUtils.getCurrentUser();
        OrderEntity order = orderRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        boolean isAdmin = hasRole(user, RoleEntity.Role.ROLE_ADMIN);
        boolean isSellerOfOrder = isSellerInOrder(user, order);
        boolean isOwner = order.getUser().getId().equals(user.getId());

        if (!isOwner && !isAdmin && !isSellerOfOrder) {
            throw new UnauthorizedException("You are not authorized to cancel this order.");
        }

        String defaultReason;
        if (securityUtils.isActingAsAdmin() && isAdmin) {
            defaultReason = "Cancelled by administrator";
        } else if (securityUtils.isActingAsSeller() && isSellerOfOrder) {
            defaultReason = "Cancelled by seller";
        } else {
            defaultReason = "Cancelled by customer";
        }

        String reason = (request != null && request.getReason() != null && !request.getReason().isBlank())
                ? request.getReason().trim()
                : defaultReason;

        performOrderCancellation(order, reason);

        OrderEntity saved = orderRepo.save(order);
        domainNotificationService.notifyOrderStatusChange(saved);
        return orderMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getSellerOrders() {

        if (!sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only approved sellers can access seller orders.");
        }

        UserEntity seller = securityUtils.getCurrentUser();

        return orderRepo.findOrdersBySellerId(seller.getId())
                .stream()
                .map(orderMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OrderResponse updateOrderStatus(Long id, UpdateOrderStatusRequest request) {

        UserEntity currentUser = securityUtils.getCurrentUser();
        OrderEntity order = orderRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        boolean isAdmin = hasRole(currentUser, RoleEntity.Role.ROLE_ADMIN);
        boolean isSellerOfOrder = isSellerInOrder(currentUser, order);

        if (!isAdmin && !isSellerOfOrder) {
            throw new UnauthorizedException("You are not authorized to update this order.");
        }
        if (!isAdmin && !sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only approved sellers can fulfill orders.");
        }

        OrderEntity.OrderStatus currentStatus = order.getStatus();
        OrderEntity.OrderStatus targetStatus = request.getStatus();

        if (currentStatus == OrderEntity.OrderStatus.CANCELLED
                || currentStatus == OrderEntity.OrderStatus.DELIVERED) {
            throw new BadRequestException("Orders that are already " + currentStatus + " cannot be updated.");
        }

        if (targetStatus == OrderEntity.OrderStatus.CANCELLED) {
            String reason = (request.getReason() != null && !request.getReason().isBlank())
                    ? request.getReason().trim()
                    : "Cancelled during fulfillment";
            performOrderCancellation(order, reason);
            OrderEntity savedCancelled = orderRepo.save(order);
            domainNotificationService.notifyOrderStatusChange(savedCancelled);
            return orderMapper.toResponse(savedCancelled);
        }

        if (order.getPaymentStatus() != OrderEntity.PaymentStatus.PAID) {
            throw new BadRequestException("Unpaid orders cannot be fulfilled until payment is confirmed.");
        }

        validateStatusTransition(currentStatus, targetStatus);

        if (targetStatus == OrderEntity.OrderStatus.SHIPPED) {
            String tracking = request.getTrackingNumber() != null ? request.getTrackingNumber().trim() : "";
            String carrier = request.getCarrierName() != null ? request.getCarrierName().trim() : "";
            if (tracking.isEmpty() || carrier.isEmpty()) {
                throw new BadRequestException("Carrier name and tracking number are required when marking an order as SHIPPED.");
            }
            order.setTrackingNumber(tracking);
            order.setCarrierName(carrier);
            if (order.getShippedAt() == null) {
                order.setShippedAt(LocalDateTime.now());
            }
        }

        if (targetStatus == OrderEntity.OrderStatus.DELIVERED) {
            if (order.getShippedAt() == null) {
                order.setShippedAt(LocalDateTime.now());
            }
            order.setDeliveredAt(LocalDateTime.now());
        }

        order.setStatus(targetStatus);
        OrderEntity savedUpdated = orderRepo.save(order);
        domainNotificationService.notifyOrderStatusChange(savedUpdated);
        return orderMapper.toResponse(savedUpdated);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        return orderRepo.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(orderMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public OrderResponse confirmOrderPayment(Long id) {
        UserEntity currentUser = securityUtils.getCurrentUser();
        if (!hasRole(currentUser, RoleEntity.Role.ROLE_ADMIN)) {
            throw new UnauthorizedException("Only administrators can manually confirm order payment.");
        }

        OrderEntity order = orderRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        if (order.getStatus() == OrderEntity.OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot confirm payment for a cancelled order.");
        }
        if (order.getPaymentStatus() == OrderEntity.PaymentStatus.PAID) {
            throw new BadRequestException("Order payment is already marked as PAID.");
        }

        List<InventoryEntity> updatedInventories = new ArrayList<>();
        for (OrderItemEntity item : order.getItems()) {
            InventoryEntity inventory = inventoryRepo.findByProductIdForUpdate(item.getProduct().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product: " + item.getProduct().getId()));

            int qty = item.getQuantity();
            inventory.setQuantity(Math.max(0, inventory.getQuantity() - qty));
            inventory.setReservedQuantity(Math.max(0, inventory.getReservedQuantity() - qty));
            updatedInventories.add(inventoryRepo.save(inventory));
        }

        paymentRepo.findByOrderId(order.getId()).ifPresent(payment -> {
            payment.setStatus(PaymentEntity.PaymentStatus.PAID);
            paymentRepo.save(payment);
        });

        order.setPaymentStatus(OrderEntity.PaymentStatus.PAID);
        if (order.getStatus() == OrderEntity.OrderStatus.PENDING) {
            order.setStatus(OrderEntity.OrderStatus.CONFIRMED);
        }

        cartRepo.findByUserId(order.getUser().getId()).ifPresent(cart -> {
            cart.getItems().clear();
            cartRepo.save(cart);
        });

        OrderEntity savedOrder = orderRepo.save(order);
        domainNotificationService.notifyOrderConfirmedAndCheckLowStock(savedOrder, updatedInventories);
        return orderMapper.toResponse(savedOrder);
    }

    @Override
    @Transactional
    public int releaseExpiredUnpaidOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(30);
        List<OrderEntity> expiredOrders = orderRepo.findByStatusAndPaymentStatusAndCreatedAtBefore(
                OrderEntity.OrderStatus.PENDING,
                OrderEntity.PaymentStatus.PENDING,
                cutoff
        );

        int cancelledCount = 0;
        for (OrderEntity order : expiredOrders) {
            try {
                performOrderCancellation(order, "Auto-cancelled: Payment not completed within 30 minutes.");
                orderRepo.save(order);
                cancelledCount++;
            } catch (Exception ex) {
                log.error("Failed to release expired unpaid order #{}: {}", order.getId(), ex.getMessage());
            }
        }
        return cancelledCount;
    }

    private void performOrderCancellation(OrderEntity order, String reason) {
        if (order.getStatus() == OrderEntity.OrderStatus.SHIPPED
                || order.getStatus() == OrderEntity.OrderStatus.DELIVERED) {
            throw new BadRequestException("Cannot cancel an order that has already been " + order.getStatus() + ".");
        }
        if (order.getStatus() == OrderEntity.OrderStatus.CANCELLED) {
            throw new BadRequestException("Order is already cancelled.");
        }

        boolean wasPaid = order.getPaymentStatus() == OrderEntity.PaymentStatus.PAID;

        for (OrderItemEntity item : order.getItems()) {
            InventoryEntity inventory = inventoryRepo.findByProductIdForUpdate(item.getProduct().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product: " + item.getProduct().getId()));

            if (wasPaid) {
                // Stock was already deducted on payment finalization -> add back to quantity
                inventory.setQuantity(inventory.getQuantity() + item.getQuantity());
            } else {
                // Stock is currently reserved -> release reserved quantity
                inventory.setReservedQuantity(Math.max(0, inventory.getReservedQuantity() - item.getQuantity()));
            }
            inventoryRepo.save(inventory);
        }

        if (wasPaid) {
            paymentRepo.findByOrderId(order.getId()).ifPresent(payment -> {
                if (payment.getRazorpayPaymentId() != null && !payment.getRazorpayPaymentId().isBlank()) {
                    try {
                        razorpayClient.payments.refund(payment.getRazorpayPaymentId());
                    } catch (RazorpayException ex) {
                        log.warn("Razorpay refund call warning for payment {}: {}", payment.getRazorpayPaymentId(), ex.getMessage());
                    }
                }
                payment.setStatus(PaymentEntity.PaymentStatus.REFUNDED);
                paymentRepo.save(payment);
            });
            order.setPaymentStatus(OrderEntity.PaymentStatus.REFUNDED);
        } else {
            paymentRepo.findByOrderId(order.getId()).ifPresent(payment -> {
                if (payment.getStatus() == PaymentEntity.PaymentStatus.PENDING) {
                    payment.setStatus(PaymentEntity.PaymentStatus.FAILED);
                    paymentRepo.save(payment);
                }
            });
            if (order.getPaymentStatus() == OrderEntity.PaymentStatus.PENDING) {
                order.setPaymentStatus(OrderEntity.PaymentStatus.FAILED);
            }
        }

        couponService.releaseCouponUsageForOrder(order);

        order.setStatus(OrderEntity.OrderStatus.CANCELLED);
        order.setCancellationReason(reason);
        order.setCancelledAt(LocalDateTime.now());
    }

    private void validateStatusTransition(OrderEntity.OrderStatus from, OrderEntity.OrderStatus to) {
        if (from == to) {
            throw new BadRequestException("Order is already in " + to + " status.");
        }

        boolean valid = switch (from) {
            case CONFIRMED -> to == OrderEntity.OrderStatus.PROCESSING
                    || to == OrderEntity.OrderStatus.SHIPPED
                    || to == OrderEntity.OrderStatus.DELIVERED;
            case PROCESSING -> to == OrderEntity.OrderStatus.SHIPPED
                    || to == OrderEntity.OrderStatus.DELIVERED;
            case SHIPPED -> to == OrderEntity.OrderStatus.DELIVERED;
            default -> false;
        };

        if (!valid) {
            throw new BadRequestException("Invalid order status transition from " + from + " to " + to + ".");
        }
    }

    private boolean hasRole(UserEntity user, RoleEntity.Role role) {
        return user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> r.getName() == role);
    }

    private boolean isSellerInOrder(UserEntity user, OrderEntity order) {
        if (order.getItems() == null) {
            return false;
        }
        return order.getItems().stream()
                .anyMatch(item -> item.getProduct() != null
                        && item.getProduct().getSeller() != null
                        && item.getProduct().getSeller().getId().equals(user.getId()));
    }
}
