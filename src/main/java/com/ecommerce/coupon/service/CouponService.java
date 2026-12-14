package com.ecommerce.coupon.service;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.coupon.dto.CouponResponse;
import com.ecommerce.coupon.dto.CouponValidationResponse;
import com.ecommerce.coupon.dto.CreateCouponRequest;
import com.ecommerce.coupon.dto.ValidateCouponRequest;
import com.ecommerce.order.entity.OrderEntity;

import java.math.BigDecimal;
import java.util.List;

public interface CouponService {

    CouponResponse createCoupon(CreateCouponRequest request);

    CouponResponse updateCoupon(Long id, CreateCouponRequest request);

    void deleteCoupon(Long id);

    List<CouponResponse> getAllCoupons();

    List<CouponResponse> getAvailableCoupons();

    CouponValidationResponse validateCoupon(ValidateCouponRequest request);

    BigDecimal redeemCouponForOrder(String code, UserEntity user, OrderEntity order, BigDecimal subtotal);

    void releaseCouponUsageForOrder(OrderEntity order);
}
