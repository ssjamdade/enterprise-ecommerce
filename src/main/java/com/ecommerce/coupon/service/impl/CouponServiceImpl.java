package com.ecommerce.coupon.service.impl;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.cart.entity.CartEntity;
import com.ecommerce.cart.repository.CartRepo;
import com.ecommerce.common.exception.BadRequestException;
import com.ecommerce.common.exception.ResourceAlreadyExistsException;
import com.ecommerce.common.exception.ResourceNotFoundException;
import com.ecommerce.coupon.dto.CouponResponse;
import com.ecommerce.coupon.dto.CouponValidationResponse;
import com.ecommerce.coupon.dto.CreateCouponRequest;
import com.ecommerce.coupon.dto.ValidateCouponRequest;
import com.ecommerce.coupon.entity.CouponEntity;
import com.ecommerce.coupon.entity.CouponUsageEntity;
import com.ecommerce.coupon.repository.CouponRepo;
import com.ecommerce.coupon.repository.CouponUsageRepo;
import com.ecommerce.coupon.service.CouponService;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CouponServiceImpl implements CouponService {

    private final CouponRepo couponRepo;
    private final CouponUsageRepo couponUsageRepo;
    private final CartRepo cartRepo;
    private final SecurityUtils securityUtils;

    @Override
    @Transactional
    public CouponResponse createCoupon(CreateCouponRequest request) {
        String normalizedCode = normalizeCode(request.getCode());
        validateCouponConfiguration(request);

        if (couponRepo.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ResourceAlreadyExistsException("Coupon code '" + normalizedCode + "' already exists.");
        }

        CouponEntity coupon = CouponEntity.builder()
                .code(normalizedCode)
                .description(request.getDescription() != null ? request.getDescription().trim() : null)
                .discountType(request.getDiscountType())
                .discountValue(request.getDiscountValue())
                .maxDiscountAmount(request.getDiscountType() == CouponEntity.DiscountType.PERCENTAGE
                        ? request.getMaxDiscountAmount()
                        : null)
                .minOrderAmount(request.getMinOrderAmount() != null ? request.getMinOrderAmount() : BigDecimal.ZERO)
                .usageLimit(request.getUsageLimit())
                .usedCount(0)
                .perUserLimit(request.getPerUserLimit() != null ? request.getPerUserLimit() : 1)
                .expiresAt(request.getExpiresAt())
                .active(request.getActive() != null ? request.getActive() : true)
                .build();

        return toResponse(couponRepo.save(coupon));
    }

    @Override
    @Transactional
    public CouponResponse updateCoupon(Long id, CreateCouponRequest request) {
        CouponEntity coupon = couponRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));

        String normalizedCode = normalizeCode(request.getCode());
        validateCouponConfiguration(request);

        if (!coupon.getCode().equalsIgnoreCase(normalizedCode)
                && couponRepo.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ResourceAlreadyExistsException("Coupon code '" + normalizedCode + "' already exists.");
        }

        coupon.setCode(normalizedCode);
        coupon.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        coupon.setDiscountType(request.getDiscountType());
        coupon.setDiscountValue(request.getDiscountValue());
        coupon.setMaxDiscountAmount(request.getDiscountType() == CouponEntity.DiscountType.PERCENTAGE
                ? request.getMaxDiscountAmount()
                : null);
        coupon.setMinOrderAmount(request.getMinOrderAmount() != null ? request.getMinOrderAmount() : BigDecimal.ZERO);
        coupon.setUsageLimit(request.getUsageLimit());
        coupon.setPerUserLimit(request.getPerUserLimit() != null ? request.getPerUserLimit() : 1);
        coupon.setExpiresAt(request.getExpiresAt());
        coupon.setActive(request.getActive() != null ? request.getActive() : true);

        return toResponse(couponRepo.save(coupon));
    }

    @Override
    @Transactional
    public void deleteCoupon(Long id) {
        CouponEntity coupon = couponRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));
        couponRepo.delete(coupon);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouponResponse> getAllCoupons() {
        return couponRepo.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouponResponse> getAvailableCoupons() {
        LocalDateTime now = LocalDateTime.now();
        return couponRepo.findByActiveTrueOrderByCreatedAtDesc()
                .stream()
                .filter(c -> c.getExpiresAt() == null || !c.getExpiresAt().isBefore(now))
                .filter(c -> c.getUsageLimit() == null || c.getUsedCount() < c.getUsageLimit())
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CouponValidationResponse validateCoupon(ValidateCouponRequest request) {
        UserEntity user = securityUtils.getCurrentUser();
        String code = normalizeCode(request.getCode());

        CouponEntity coupon = couponRepo.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BadRequestException("Invalid promo code '" + code + "'."));

        BigDecimal orderSubtotal = request.getOrderAmount();
        if (orderSubtotal == null) {
            CartEntity cart = cartRepo.findByUserId(user.getId())
                    .orElseThrow(() -> new BadRequestException("Your cart is empty."));
            orderSubtotal = cart.getItems().stream()
                    .map(item -> item.getProduct().getPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        validateEligibility(coupon, user.getId(), orderSubtotal);

        BigDecimal discountAmount = calculateDiscount(coupon, orderSubtotal);
        BigDecimal finalAmount = orderSubtotal.subtract(discountAmount).max(BigDecimal.ZERO);

        return CouponValidationResponse.builder()
                .valid(true)
                .code(coupon.getCode())
                .description(coupon.getDescription())
                .discountType(coupon.getDiscountType())
                .discountValue(coupon.getDiscountValue())
                .originalAmount(orderSubtotal)
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .message("Promo code '" + coupon.getCode() + "' applied! You save ₹" + discountAmount + ".")
                .build();
    }

    @Override
    @Transactional
    public BigDecimal redeemCouponForOrder(String code, UserEntity user, OrderEntity order, BigDecimal subtotal) {
        String normalizedCode = normalizeCode(code);

        CouponEntity coupon = couponRepo.findByCodeForUpdate(normalizedCode)
                .orElseThrow(() -> new BadRequestException("Invalid promo code '" + normalizedCode + "'."));

        validateEligibility(coupon, user.getId(), subtotal);

        BigDecimal discountAmount = calculateDiscount(coupon, subtotal);

        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepo.save(coupon);

        CouponUsageEntity usage = CouponUsageEntity.builder()
                .coupon(coupon)
                .user(user)
                .order(order)
                .discountApplied(discountAmount)
                .build();
        couponUsageRepo.save(usage);

        return discountAmount;
    }

    @Override
    @Transactional
    public void releaseCouponUsageForOrder(OrderEntity order) {
        couponUsageRepo.findByOrderId(order.getId()).ifPresent(usage -> {
            CouponEntity coupon = usage.getCoupon();
            if (coupon != null) {
                coupon.setUsedCount(Math.max(0, coupon.getUsedCount() - 1));
                couponRepo.save(coupon);
            }
            couponUsageRepo.delete(usage);
        });
    }

    private void validateCouponConfiguration(CreateCouponRequest request) {
        if (request.getDiscountType() == CouponEntity.DiscountType.PERCENTAGE
                && request.getDiscountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BadRequestException("Percentage discount cannot exceed 100%.");
        }
    }

    private void validateEligibility(CouponEntity coupon, Long userId, BigDecimal orderSubtotal) {
        if (!Boolean.TRUE.equals(coupon.getActive())) {
            throw new BadRequestException("This promo code is currently inactive.");
        }
        if (coupon.getExpiresAt() != null && coupon.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("This promo code has expired.");
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new BadRequestException("This promo code has reached its redemption limit.");
        }
        long userUses = couponUsageRepo.countByCouponIdAndUserId(coupon.getId(), userId);
        if (coupon.getPerUserLimit() != null && userUses >= coupon.getPerUserLimit()) {
            throw new BadRequestException("You have already redeemed promo code '" + coupon.getCode() + "'.");
        }
        if (coupon.getMinOrderAmount() != null
                && orderSubtotal.compareTo(coupon.getMinOrderAmount()) < 0) {
            throw new BadRequestException(
                    "Minimum order amount of ₹" + coupon.getMinOrderAmount() + " is required to use this promo code."
            );
        }
    }

    private BigDecimal calculateDiscount(CouponEntity coupon, BigDecimal subtotal) {
        BigDecimal discount;
        if (coupon.getDiscountType() == CouponEntity.DiscountType.PERCENTAGE) {
            discount = subtotal
                    .multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

            if (coupon.getMaxDiscountAmount() != null
                    && discount.compareTo(coupon.getMaxDiscountAmount()) > 0) {
                discount = coupon.getMaxDiscountAmount();
            }
        } else {
            discount = coupon.getDiscountValue();
        }

        if (discount.compareTo(subtotal) > 0) {
            discount = subtotal;
        }
        return discount.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    private CouponResponse toResponse(CouponEntity entity) {
        boolean isExpired = entity.getExpiresAt() != null
                && entity.getExpiresAt().isBefore(LocalDateTime.now());

        return CouponResponse.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .description(entity.getDescription())
                .discountType(entity.getDiscountType())
                .discountValue(entity.getDiscountValue())
                .maxDiscountAmount(entity.getMaxDiscountAmount())
                .minOrderAmount(entity.getMinOrderAmount())
                .usageLimit(entity.getUsageLimit())
                .usedCount(entity.getUsedCount())
                .perUserLimit(entity.getPerUserLimit())
                .expiresAt(entity.getExpiresAt())
                .active(entity.getActive())
                .expired(isExpired)
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
