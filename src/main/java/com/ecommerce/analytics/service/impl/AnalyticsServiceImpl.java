package com.ecommerce.analytics.service.impl;

import com.ecommerce.analytics.dto.*;
import com.ecommerce.analytics.service.AnalyticsService;
import com.ecommerce.auth.entity.RoleEntity;
import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.auth.repository.UserRepo;
import com.ecommerce.common.exception.UnauthorizedException;
import com.ecommerce.coupon.repository.CouponRepo;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.order.entity.OrderItemEntity;
import com.ecommerce.order.repo.OrderRepo;
import com.ecommerce.product.entity.InventoryEntity;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.product.repository.ProductRepo;
import com.ecommerce.security.SecurityUtils;
import com.ecommerce.seller.repository.SellerKycRepo;
import com.ecommerce.seller.service.SellerKycService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

    private final ProductRepo productRepo;
    private final OrderRepo orderRepo;
    private final UserRepo userRepo;
    private final SellerKycRepo sellerKycRepo;
    private final CouponRepo couponRepo;
    private final SecurityUtils securityUtils;
    private final SellerKycService sellerKycService;

    @Override
    @Transactional(readOnly = true)
    public SellerAnalyticsResponse getSellerAnalytics() {
        if (!sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only verified sellers with approved KYC can access seller analytics.");
        }

        UserEntity seller = securityUtils.getCurrentUser();
        Long sellerId = seller.getId();

        List<ProductEntity> sellerProducts = productRepo.findAllBySellerIdWithDetails(sellerId);
        List<OrderEntity> sellerOrders = orderRepo.findOrdersBySellerId(sellerId);

        BigDecimal totalRevenue = BigDecimal.ZERO;
        List<OrderItemEntity> paidSellerItems = new ArrayList<>();
        Map<LocalDate, BigDecimal> dailyRevenueMap = new HashMap<>();
        Map<LocalDate, Long> dailyOrderCountMap = new HashMap<>();

        for (OrderEntity order : sellerOrders) {
            if (!isPaidActiveOrder(order)) {
                continue;
            }
            BigDecimal orderSellerSubtotal = BigDecimal.ZERO;
            for (OrderItemEntity item : order.getItems()) {
                if (item.getProduct() != null
                        && item.getProduct().getSeller() != null
                        && sellerId.equals(item.getProduct().getSeller().getId())) {
                    BigDecimal lineTotal = item.getSubtotal() != null ? item.getSubtotal() : BigDecimal.ZERO;
                    orderSellerSubtotal = orderSellerSubtotal.add(lineTotal);
                    paidSellerItems.add(item);
                }
            }
            totalRevenue = totalRevenue.add(orderSellerSubtotal);

            if (order.getCreatedAt() != null) {
                LocalDate day = order.getCreatedAt().toLocalDate();
                dailyRevenueMap.merge(day, orderSellerSubtotal, BigDecimal::add);
                dailyOrderCountMap.merge(day, 1L, Long::sum);
            }
        }

        long pendingFulfillment = sellerOrders.stream()
                .filter(o -> o.getStatus() == OrderEntity.OrderStatus.CONFIRMED
                        || o.getStatus() == OrderEntity.OrderStatus.PROCESSING)
                .count();
        long shippedCount = sellerOrders.stream()
                .filter(o -> o.getStatus() == OrderEntity.OrderStatus.SHIPPED)
                .count();
        long deliveredCount = sellerOrders.stream()
                .filter(o -> o.getStatus() == OrderEntity.OrderStatus.DELIVERED)
                .count();

        List<LowStockProductMetric> lowStockAlerts = buildLowStockAlerts(sellerProducts);
        long outOfStockCount = sellerProducts.stream()
                .filter(p -> getAvailableStock(p) == 0)
                .count();
        long activeProducts = sellerProducts.stream()
                .filter(p -> Boolean.TRUE.equals(p.getActive()))
                .count();

        BigDecimal avgRating = calculateAverageCatalogRating(sellerProducts);

        return SellerAnalyticsResponse.builder()
                .totalRevenue(totalRevenue)
                .totalOrders((long) sellerOrders.size())
                .pendingFulfillmentOrders(pendingFulfillment)
                .shippedOrders(shippedCount)
                .deliveredOrders(deliveredCount)
                .totalProducts((long) sellerProducts.size())
                .activeProducts(activeProducts)
                .outOfStockCount(outOfStockCount)
                .lowStockCount((long) lowStockAlerts.size())
                .averageProductRating(avgRating)
                .revenueTrend(build7DayTrend(dailyRevenueMap, dailyOrderCountMap))
                .orderStatusBreakdown(buildOrderStatusBreakdown(sellerOrders))
                .topSellingProducts(buildTopSellingProducts(paidSellerItems))
                .lowStockAlerts(lowStockAlerts)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminAnalyticsResponse getAdminAnalytics() {
        UserEntity currentUser = securityUtils.getCurrentUser();
        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleEntity.Role.ROLE_ADMIN);
        if (!isAdmin) {
            throw new UnauthorizedException("Administrator permissions required to view platform analytics.");
        }

        List<ProductEntity> allProducts = productRepo.findAllWithDetails();
        List<OrderEntity> allOrders = orderRepo.findAllByOrderByCreatedAtDesc();

        BigDecimal totalGmv = BigDecimal.ZERO;
        BigDecimal totalDiscounts = BigDecimal.ZERO;
        long paidOrdersCount = 0L;
        long cancelledOrdersCount = 0L;

        List<OrderItemEntity> paidItems = new ArrayList<>();
        Map<LocalDate, BigDecimal> dailyRevenueMap = new HashMap<>();
        Map<LocalDate, Long> dailyOrderCountMap = new HashMap<>();

        for (OrderEntity order : allOrders) {
            if (order.getStatus() == OrderEntity.OrderStatus.CANCELLED) {
                cancelledOrdersCount++;
                continue;
            }
            if (order.getPaymentStatus() == OrderEntity.PaymentStatus.PAID) {
                paidOrdersCount++;
                BigDecimal amount = order.getTotalAmount() != null ? order.getTotalAmount() : BigDecimal.ZERO;
                BigDecimal discount = order.getDiscountAmount() != null ? order.getDiscountAmount() : BigDecimal.ZERO;
                totalGmv = totalGmv.add(amount);
                totalDiscounts = totalDiscounts.add(discount);
                paidItems.addAll(order.getItems());

                if (order.getCreatedAt() != null) {
                    LocalDate day = order.getCreatedAt().toLocalDate();
                    dailyRevenueMap.merge(day, amount, BigDecimal::add);
                    dailyOrderCountMap.merge(day, 1L, Long::sum);
                }
            }
        }

        List<LowStockProductMetric> lowStockAlerts = buildLowStockAlerts(allProducts);
        long outOfStockCount = allProducts.stream()
                .filter(p -> getAvailableStock(p) == 0)
                .count();
        long activeProducts = allProducts.stream()
                .filter(p -> Boolean.TRUE.equals(p.getActive()))
                .count();

        LocalDateTime now = LocalDateTime.now();
        long activeCoupons = couponRepo.findByActiveTrueOrderByCreatedAtDesc().stream()
                .filter(c -> c.getExpiresAt() == null || !c.getExpiresAt().isBefore(now))
                .count();

        return AdminAnalyticsResponse.builder()
                .totalGmv(totalGmv)
                .totalDiscountsGiven(totalDiscounts)
                .totalOrders((long) allOrders.size())
                .paidOrders(paidOrdersCount)
                .cancelledOrders(cancelledOrdersCount)
                .totalUsers(userRepo.count())
                .approvedSellers(sellerKycRepo.countByOverallStatus("APPROVED"))
                .pendingKycCount(sellerKycRepo.countByOverallStatus("PENDING_REVIEW"))
                .actionRequiredKycCount(sellerKycRepo.countByOverallStatus("ACTION_REQUIRED"))
                .totalProducts((long) allProducts.size())
                .activeProducts(activeProducts)
                .lowStockCount((long) lowStockAlerts.size())
                .outOfStockCount(outOfStockCount)
                .activeCouponsCount(activeCoupons)
                .revenueTrend(build7DayTrend(dailyRevenueMap, dailyOrderCountMap))
                .orderStatusBreakdown(buildOrderStatusBreakdown(allOrders))
                .topSellingProducts(buildTopSellingProducts(paidItems))
                .lowStockAlerts(lowStockAlerts)
                .build();
    }

    private boolean isPaidActiveOrder(OrderEntity order) {
        return order.getPaymentStatus() == OrderEntity.PaymentStatus.PAID
                && order.getStatus() != OrderEntity.OrderStatus.CANCELLED;
    }

    private int getAvailableStock(ProductEntity product) {
        InventoryEntity inv = product.getInventory();
        if (inv == null) {
            return 0;
        }
        return Math.max(0, inv.getQuantity() - inv.getReservedQuantity());
    }

    private List<LowStockProductMetric> buildLowStockAlerts(List<ProductEntity> products) {
        return products.stream()
                .map(p -> {
                    InventoryEntity inv = p.getInventory();
                    int qty = inv != null ? inv.getQuantity() : 0;
                    int reserved = inv != null ? inv.getReservedQuantity() : 0;
                    int available = Math.max(0, qty - reserved);
                    int threshold = inv != null && inv.getLowStockThreshold() != null ? inv.getLowStockThreshold() : 5;
                    return LowStockProductMetric.builder()
                            .productId(p.getId())
                            .productName(p.getName())
                            .sku(p.getSku())
                            .categoryName(p.getCategory() != null ? p.getCategory().getName() : "Uncategorized")
                            .quantity(qty)
                            .reservedQuantity(reserved)
                            .availableQuantity(available)
                            .lowStockThreshold(threshold)
                            .active(Boolean.TRUE.equals(p.getActive()))
                            .build();
                })
                .filter(m -> m.getAvailableQuantity() <= m.getLowStockThreshold())
                .sorted(Comparator.comparingInt(LowStockProductMetric::getAvailableQuantity))
                .toList();
    }

    private Map<String, Long> buildOrderStatusBreakdown(List<OrderEntity> orders) {
        Map<String, Long> breakdown = new LinkedHashMap<>();
        for (OrderEntity.OrderStatus status : OrderEntity.OrderStatus.values()) {
            breakdown.put(status.name(), 0L);
        }
        for (OrderEntity order : orders) {
            if (order.getStatus() != null) {
                breakdown.merge(order.getStatus().name(), 1L, Long::sum);
            }
        }
        return breakdown;
    }

    private List<DailyRevenuePoint> build7DayTrend(
            Map<LocalDate, BigDecimal> dailyRevenueMap,
            Map<LocalDate, Long> dailyOrderCountMap
    ) {
        LocalDate today = LocalDate.now();
        List<DailyRevenuePoint> points = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            points.add(DailyRevenuePoint.builder()
                    .date(day.toString())
                    .revenue(dailyRevenueMap.getOrDefault(day, BigDecimal.ZERO))
                    .orderCount(dailyOrderCountMap.getOrDefault(day, 0L))
                    .build());
        }
        return points;
    }

    private List<TopProductMetric> buildTopSellingProducts(List<OrderItemEntity> items) {
        Map<Long, ProductSalesAccumulator> map = new HashMap<>();
        for (OrderItemEntity item : items) {
            if (item.getProduct() == null) {
                continue;
            }
            ProductEntity product = item.getProduct();
            ProductSalesAccumulator acc = map.computeIfAbsent(
                    product.getId(),
                    id -> new ProductSalesAccumulator(product)
            );
            acc.unitsSold += item.getQuantity() != null ? item.getQuantity() : 0;
            acc.revenue = acc.revenue.add(item.getSubtotal() != null ? item.getSubtotal() : BigDecimal.ZERO);
        }

        return map.values().stream()
                .sorted((a, b) -> b.revenue.compareTo(a.revenue))
                .limit(5)
                .map(acc -> TopProductMetric.builder()
                        .productId(acc.product.getId())
                        .productName(acc.product.getName())
                        .sku(acc.product.getSku())
                        .unitsSold(acc.unitsSold)
                        .revenue(acc.revenue)
                        .currentStock(getAvailableStock(acc.product))
                        .averageRating(acc.product.getAverageRating() != null ? acc.product.getAverageRating() : BigDecimal.ZERO)
                        .build())
                .toList();
    }

    private BigDecimal calculateAverageCatalogRating(List<ProductEntity> products) {
        List<ProductEntity> rated = products.stream()
                .filter(p -> p.getReviewCount() != null && p.getReviewCount() > 0 && p.getAverageRating() != null)
                .toList();
        if (rated.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = rated.stream()
                .map(ProductEntity::getAverageRating)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(rated.size()), 2, RoundingMode.HALF_UP);
    }

    private static final class ProductSalesAccumulator {
        final ProductEntity product;
        long unitsSold = 0;
        BigDecimal revenue = BigDecimal.ZERO;

        ProductSalesAccumulator(ProductEntity product) {
            this.product = product;
        }
    }
}
