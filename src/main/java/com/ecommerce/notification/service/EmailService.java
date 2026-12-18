package com.ecommerce.notification.service;

import com.ecommerce.notification.event.EmailNotificationEvent;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final NotificationLogService notificationLogService;

    @Value("${app.notifications.email.enabled:true}")
    private boolean emailEnabled;

    @Value("${app.notifications.email.from:no-reply@enterprise-ecommerce.local}")
    private String fromAddress;

    @Value("${app.notifications.email.brand-name:Enterprise E-Commerce}")
    private String brandName;

    public void processAndSend(EmailNotificationEvent event) {
        if (event == null || event.getRecipientEmail() == null || event.getRecipientEmail().isBlank()) {
            return;
        }

        if (!emailEnabled) {
            log.info("Email notifications disabled; skipping logId={} ({})",
                    event.getNotificationLogId(), event.getTemplateType());
            notificationLogService.markSent(event.getNotificationLogId(), "SKIPPED_DISABLED");
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );

            helper.setFrom(fromAddress);
            helper.setTo(event.getRecipientEmail());
            helper.setSubject(event.getSubject());
            helper.setText(buildHtmlBody(event), true);

            mailSender.send(message);
            notificationLogService.markSent(event.getNotificationLogId(), "SENT");
            log.info("Sent email [{}] to {} (logId={})",
                    event.getTemplateType(), event.getRecipientEmail(), event.getNotificationLogId());
        } catch (MailException | MessagingException ex) {
            log.error("Failed sending email [{}] to {} (logId={}): {}",
                    event.getTemplateType(), event.getRecipientEmail(), event.getNotificationLogId(), ex.getMessage());
            notificationLogService.recordAttemptFailure(event.getNotificationLogId(), ex.getMessage());
            throw new IllegalStateException("Email delivery failed: " + ex.getMessage(), ex);
        }
    }

    private String buildHtmlBody(EmailNotificationEvent event) {
        String greetingName = safe(
                event.getRecipientName() != null && !event.getRecipientName().isBlank()
                        ? event.getRecipientName()
                        : "Customer"
        );

        String content = switch (event.getTemplateType()) {
            case ORDER_CONFIRMED -> buildOrderConfirmedContent(event, greetingName);
            case ORDER_SHIPPED -> buildOrderShippedContent(event, greetingName);
            case ORDER_DELIVERED -> buildOrderDeliveredContent(event, greetingName);
            case ORDER_CANCELLED -> buildOrderCancelledContent(event, greetingName);
            case KYC_APPROVED -> buildKycApprovedContent(event, greetingName);
            case KYC_ACTION_REQUIRED -> buildKycActionRequiredContent(event, greetingName);
            case LOW_STOCK_ALERT -> buildLowStockContent(event, greetingName);
            case TEST_EMAIL -> buildTestEmailContent(greetingName);
        };

        return """
                <!DOCTYPE html>
                <html>
                <body style="margin:0;padding:24px;background:#f8fafc;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
                  <div style="max-width:600px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:16px;overflow:hidden;">
                    <div style="background:#4f46e5;padding:20px 24px;color:#ffffff;">
                      <div style="font-size:12px;letter-spacing:1px;text-transform:uppercase;opacity:0.85;font-weight:700;">%s</div>
                      <div style="font-size:20px;font-weight:800;margin-top:4px;">%s</div>
                    </div>
                    <div style="padding:24px;font-size:14px;line-height:1.6;">
                      %s
                    </div>
                    <div style="padding:16px 24px;background:#f1f5f9;font-size:12px;color:#64748b;border-top:1px solid #e2e8f0;">
                      Sent asynchronously via RabbitMQ Event Queue · %s
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(safe(brandName), safe(event.getSubject()), content, safe(brandName));
    }

    private String buildOrderConfirmedContent(EmailNotificationEvent event, String greetingName) {
        StringBuilder itemsHtml = new StringBuilder();
        if (event.getItemSummaries() != null && !event.getItemSummaries().isEmpty()) {
            itemsHtml.append("<ul style=\"margin:8px 0 16px;padding-left:18px;\">");
            for (String item : event.getItemSummaries()) {
                itemsHtml.append("<li>").append(safe(item)).append("</li>");
            }
            itemsHtml.append("</ul>");
        }

        String discountLine = (event.getDiscountAmount() != null && event.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0)
                ? "<p style=\"margin:4px 0;color:#047857;\"><strong>Coupon Savings (%s):</strong> -₹%s</p>"
                .formatted(safe(event.getCouponCode() != null ? event.getCouponCode() : "PROMO"), formatMoney(event.getDiscountAmount()))
                : "";

        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Thank you for your payment! Your order <strong>#%s</strong> has been confirmed and is now being prepared by the seller.</p>
                <div style="background:#f8fafc;border:1px solid #e2e8f0;border-radius:12px;padding:16px;margin:16px 0;">
                  <p style="margin:0 0 8px;"><strong>Order Items:</strong></p>
                  %s
                  %s
                  <p style="margin:8px 0 0;font-size:16px;"><strong>Total Paid: ₹%s</strong></p>
                </div>
                <p><strong>Shipping To:</strong> %s</p>
                """.formatted(
                greetingName,
                event.getOrderId(),
                itemsHtml.toString(),
                discountLine,
                formatMoney(event.getTotalAmount()),
                safe(event.getShippingAddress())
        );
    }

    private String buildOrderShippedContent(EmailNotificationEvent event, String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Good news! Your order <strong>#%s</strong> has been shipped.</p>
                <div style="background:#f0f9ff;border:1px solid #bae6fd;border-radius:12px;padding:16px;margin:16px 0;">
                  <p style="margin:4px 0;"><strong>Carrier:</strong> %s</p>
                  <p style="margin:4px 0;"><strong>Tracking Number:</strong> %s</p>
                </div>
                <p><strong>Delivery Address:</strong> %s</p>
                """.formatted(
                greetingName,
                event.getOrderId(),
                safe(event.getCarrierName()),
                safe(event.getTrackingNumber()),
                safe(event.getShippingAddress())
        );
    }

    private String buildOrderDeliveredContent(EmailNotificationEvent event, String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Your order <strong>#%s</strong> has been marked as <strong>DELIVERED</strong>.</p>
                <p>We hope you love your purchase! You can now submit a verified review on the product page from your Order History.</p>
                """.formatted(greetingName, event.getOrderId());
    }

    private String buildOrderCancelledContent(EmailNotificationEvent event, String greetingName) {
        String refundNote = "REFUNDED".equalsIgnoreCase(event.getPaymentStatus())
                ? "<p style=\"color:#047857;font-weight:600;\">Your payment refund has been initiated to your original payment method.</p>"
                : "";
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Your order <strong>#%s</strong> has been cancelled.</p>
                <p><strong>Reason:</strong> %s</p>
                %s
                """.formatted(
                greetingName,
                event.getOrderId(),
                safe(event.getReason() != null ? event.getReason() : "Order cancelled"),
                refundNote
        );
    }

    private String buildKycApprovedContent(EmailNotificationEvent event, String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Congratulations! Your Seller KYC verification for store <strong>%s</strong> has been <strong>APPROVED</strong>.</p>
                <p>You now have full access to list products, fulfill customer orders, and track revenue analytics.</p>
                """.formatted(greetingName, safe(event.getStoreName()));
    }

    private String buildKycActionRequiredContent(EmailNotificationEvent event, String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>An administrator reviewed your Seller KYC application for <strong>%s</strong> and requested updates before final approval.</p>
                <div style="background:#fffbeb;border:1px solid #fde68a;border-radius:12px;padding:16px;margin:16px 0;">
                  <p style="margin:4px 0;"><strong>Flagged Step:</strong> %s</p>
                  <p style="margin:4px 0;"><strong>Reviewer Feedback:</strong> %s</p>
                </div>
                <p>Please log in and visit your Seller Onboarding page to update and resubmit your application.</p>
                """.formatted(
                greetingName,
                safe(event.getStoreName()),
                safe(event.getKycStep()),
                safe(event.getKycNotes() != null ? event.getKycNotes() : "Please review flagged documents.")
        );
    }

    private String buildLowStockContent(EmailNotificationEvent event, String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>Inventory alert: your listed product is running low on available stock.</p>
                <div style="background:#fff1f2;border:1px solid #fecdd3;border-radius:12px;padding:16px;margin:16px 0;">
                  <p style="margin:4px 0;"><strong>Product:</strong> %s</p>
                  <p style="margin:4px 0;"><strong>SKU:</strong> %s</p>
                  <p style="margin:4px 0;"><strong>Available Quantity:</strong> %s units (Threshold: %s)</p>
                </div>
                <p>Use the Quick Restock control in your Seller Analytics dashboard to replenish stock.</p>
                """.formatted(
                greetingName,
                safe(event.getProductName()),
                safe(event.getSku()),
                event.getAvailableQuantity(),
                event.getLowStockThreshold()
        );
    }

    private String buildTestEmailContent(String greetingName) {
        return """
                <p>Hi <strong>%s</strong>,</p>
                <p>This test notification traveled cleanly through your <strong>RabbitMQ Topic Exchange → Email Queue → Spring AMQP Consumer → SMTP</strong> pipeline.</p>
                <p>Everything is working properly!</p>
                """.formatted(greetingName);
    }

    private String safe(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    private String formatMoney(BigDecimal amount) {
        return amount == null ? "0.00" : amount.toPlainString();
    }
}
