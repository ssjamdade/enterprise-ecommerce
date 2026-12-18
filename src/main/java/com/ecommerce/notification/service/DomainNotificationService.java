package com.ecommerce.notification.service;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.notification.config.RabbitMqConfig;
import com.ecommerce.notification.event.EmailNotificationEvent;
import com.ecommerce.notification.event.EmailTemplateType;
import com.ecommerce.notification.producer.NotificationPublisher;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.product.entity.InventoryEntity;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.seller.entity.SellerKycEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DomainNotificationService {

    private final NotificationPublisher notificationPublisher;

    public void notifyOrderConfirmedAndCheckLowStock(
            OrderEntity order,
            List<InventoryEntity> updatedInventories
    ) {
        if (order == null || order.getUser() == null) {
            return;
        }

        UserEntity customer = order.getUser();
        List<String> summaries = order.getItems() == null
                ? List.of()
                : order.getItems().stream()
                .map(i -> i.getQuantity() + "x " + i.getProductName() + " (₹" + i.getSubtotal() + ")")
                .toList();

        EmailNotificationEvent confirmedEvent = EmailNotificationEvent.builder()
                .templateType(EmailTemplateType.ORDER_CONFIRMED)
                .recipientEmail(customer.getEmail())
                .recipientName(customer.getFirstName())
                .subject("Order #" + order.getId() + " Confirmed - Payment Receipt")
                .referenceType("ORDER")
                .referenceId(order.getId())
                .orderId(order.getId())
                .orderStatus(order.getStatus().name())
                .paymentStatus(order.getPaymentStatus().name())
                .subtotalAmount(order.getSubtotalAmount())
                .discountAmount(order.getDiscountAmount())
                .couponCode(order.getCouponCode())
                .totalAmount(order.getTotalAmount())
                .shippingAddress(formatShippingAddress(order))
                .itemSummaries(summaries)
                .build();

        notificationPublisher.queueAfterCommit(RabbitMqConfig.RK_ORDER_CONFIRMED, confirmedEvent);

        if (updatedInventories != null) {
            for (InventoryEntity inv : updatedInventories) {
                if (inv == null || inv.getProduct() == null || inv.getProduct().getSeller() == null) {
                    continue;
                }
                int available = Math.max(0, inv.getQuantity() - inv.getReservedQuantity());
                int threshold = inv.getLowStockThreshold() != null ? inv.getLowStockThreshold() : 5;
                if (available <= threshold) {
                    ProductEntity product = inv.getProduct();
                    UserEntity seller = product.getSeller();
                    EmailNotificationEvent lowStockEvent = EmailNotificationEvent.builder()
                            .templateType(EmailTemplateType.LOW_STOCK_ALERT)
                            .recipientEmail(seller.getEmail())
                            .recipientName(seller.getFirstName())
                            .subject("Low Stock Alert: " + product.getName() + " (" + available + " left)")
                            .referenceType("PRODUCT")
                            .referenceId(product.getId())
                            .productName(product.getName())
                            .sku(product.getSku())
                            .availableQuantity(available)
                            .lowStockThreshold(threshold)
                            .build();
                    notificationPublisher.queueAfterCommit(RabbitMqConfig.RK_LOW_STOCK, lowStockEvent);
                }
            }
        }
    }

    public void notifyOrderStatusChange(OrderEntity order) {
        if (order == null || order.getUser() == null || order.getStatus() == null) {
            return;
        }

        EmailTemplateType templateType = switch (order.getStatus()) {
            case SHIPPED -> EmailTemplateType.ORDER_SHIPPED;
            case DELIVERED -> EmailTemplateType.ORDER_DELIVERED;
            case CANCELLED -> EmailTemplateType.ORDER_CANCELLED;
            default -> null;
        };

        if (templateType == null) {
            return;
        }

        String subject = switch (templateType) {
            case ORDER_SHIPPED -> "Order #" + order.getId() + " Has Shipped!";
            case ORDER_DELIVERED -> "Order #" + order.getId() + " Delivered";
            case ORDER_CANCELLED -> "Order #" + order.getId() + " Cancelled";
            default -> "Order #" + order.getId() + " Update";
        };

        UserEntity customer = order.getUser();
        EmailNotificationEvent event = EmailNotificationEvent.builder()
                .templateType(templateType)
                .recipientEmail(customer.getEmail())
                .recipientName(customer.getFirstName())
                .subject(subject)
                .referenceType("ORDER")
                .referenceId(order.getId())
                .orderId(order.getId())
                .orderStatus(order.getStatus().name())
                .paymentStatus(order.getPaymentStatus().name())
                .shippingAddress(formatShippingAddress(order))
                .trackingNumber(order.getTrackingNumber())
                .carrierName(order.getCarrierName())
                .reason(order.getCancellationReason())
                .build();

        notificationPublisher.queueAfterCommit(RabbitMqConfig.RK_ORDER_STATUS, event);
    }

    public void notifyKycDecision(SellerKycEntity kyc, String step, String rejectionReason) {
        if (kyc == null || kyc.getUser() == null || kyc.getOverallStatus() == null) {
            return;
        }

        UserEntity seller = kyc.getUser();
        if ("APPROVED".equalsIgnoreCase(kyc.getOverallStatus())) {
            EmailNotificationEvent event = EmailNotificationEvent.builder()
                    .templateType(EmailTemplateType.KYC_APPROVED)
                    .recipientEmail(seller.getEmail())
                    .recipientName(seller.getFirstName())
                    .subject("Seller KYC Approved - Welcome " + kyc.getStoreName() + "!")
                    .referenceType("SELLER_KYC")
                    .referenceId(kyc.getId())
                    .storeName(kyc.getStoreName())
                    .kycOverallStatus(kyc.getOverallStatus())
                    .build();
            notificationPublisher.queueAfterCommit(RabbitMqConfig.RK_KYC_DECISION, event);
        } else if ("ACTION_REQUIRED".equalsIgnoreCase(kyc.getOverallStatus())) {
            EmailNotificationEvent event = EmailNotificationEvent.builder()
                    .templateType(EmailTemplateType.KYC_ACTION_REQUIRED)
                    .recipientEmail(seller.getEmail())
                    .recipientName(seller.getFirstName())
                    .subject("Action Required on Seller KYC for " + kyc.getStoreName())
                    .referenceType("SELLER_KYC")
                    .referenceId(kyc.getId())
                    .storeName(kyc.getStoreName())
                    .kycOverallStatus(kyc.getOverallStatus())
                    .kycStep(step)
                    .kycNotes(rejectionReason != null && !rejectionReason.isBlank() ? rejectionReason : kyc.getAdminNotes())
                    .build();
            notificationPublisher.queueAfterCommit(RabbitMqConfig.RK_KYC_DECISION, event);
        }
    }

    private String formatShippingAddress(OrderEntity order) {
        return String.format("%s, %s, %s, %s - %s (%s)",
                safeStr(order.getShippingFullName()),
                safeStr(order.getShippingAddressLine()),
                safeStr(order.getShippingCity()),
                safeStr(order.getShippingState()),
                safeStr(order.getShippingPincode()),
                safeStr(order.getShippingCountry()));
    }

    private String safeStr(String s) {
        return s == null ? "" : s;
    }
}
