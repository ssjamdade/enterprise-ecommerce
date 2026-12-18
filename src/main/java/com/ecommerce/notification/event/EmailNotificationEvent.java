package com.ecommerce.notification.event;

import lombok.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailNotificationEvent implements Serializable {

    private Long notificationLogId;
    private EmailTemplateType templateType;
    private String recipientEmail;
    private String recipientName;
    private String subject;
    private String referenceType;
    private Long referenceId;

    // Order / Payment details
    private Long orderId;
    private String orderStatus;
    private String paymentStatus;
    private BigDecimal subtotalAmount;
    private BigDecimal discountAmount;
    private String couponCode;
    private BigDecimal totalAmount;
    private String shippingAddress;
    private String trackingNumber;
    private String carrierName;
    private String reason;
    @Builder.Default
    private List<String> itemSummaries = new ArrayList<>();

    // Seller KYC details
    private String storeName;
    private String kycOverallStatus;
    private String kycStep;
    private String kycNotes;

    // Low-stock alert details
    private String productName;
    private String sku;
    private Integer availableQuantity;
    private Integer lowStockThreshold;
}
