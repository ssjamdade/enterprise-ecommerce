package com.ecommerce.coupon.repository;

import com.ecommerce.coupon.entity.CouponUsageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CouponUsageRepo extends JpaRepository<CouponUsageEntity, Long> {

    long countByCouponIdAndUserId(Long couponId, Long userId);

    Optional<CouponUsageEntity> findByOrderId(Long orderId);
}
