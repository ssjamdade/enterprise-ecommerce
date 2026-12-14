package com.ecommerce.coupon.controller;

import com.ecommerce.common.response.ApiResponse;
import com.ecommerce.coupon.dto.CouponResponse;
import com.ecommerce.coupon.dto.CouponValidationResponse;
import com.ecommerce.coupon.dto.ValidateCouponRequest;
import com.ecommerce.coupon.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @GetMapping("/available")
    public ResponseEntity<ApiResponse<List<CouponResponse>>> getAvailableCoupons() {
        return ResponseEntity.ok(
                ApiResponse.<List<CouponResponse>>builder()
                        .success(true)
                        .message("Available promo codes fetched successfully.")
                        .data(couponService.getAvailableCoupons())
                        .build()
        );
    }

    @PostMapping("/validate")
    public ResponseEntity<ApiResponse<CouponValidationResponse>> validateCoupon(
            @Valid @RequestBody ValidateCouponRequest request) {
        return ResponseEntity.ok(
                ApiResponse.<CouponValidationResponse>builder()
                        .success(true)
                        .message("Coupon validated successfully.")
                        .data(couponService.validateCoupon(request))
                        .build()
        );
    }
}
