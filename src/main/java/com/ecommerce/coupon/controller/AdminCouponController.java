package com.ecommerce.coupon.controller;

import com.ecommerce.common.response.ApiResponse;
import com.ecommerce.coupon.dto.CouponResponse;
import com.ecommerce.coupon.dto.CreateCouponRequest;
import com.ecommerce.coupon.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/coupons")
@RequiredArgsConstructor
public class AdminCouponController {

    private final CouponService couponService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<CouponResponse>>> getAllCoupons() {
        return ResponseEntity.ok(
                ApiResponse.<List<CouponResponse>>builder()
                        .success(true)
                        .message("Coupons fetched successfully.")
                        .data(couponService.getAllCoupons())
                        .build()
        );
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CouponResponse>> createCoupon(
            @Valid @RequestBody CreateCouponRequest request) {
        return ResponseEntity.ok(
                ApiResponse.<CouponResponse>builder()
                        .success(true)
                        .message("Coupon created successfully.")
                        .data(couponService.createCoupon(request))
                        .build()
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CouponResponse>> updateCoupon(
            @PathVariable Long id,
            @Valid @RequestBody CreateCouponRequest request) {
        return ResponseEntity.ok(
                ApiResponse.<CouponResponse>builder()
                        .success(true)
                        .message("Coupon updated successfully.")
                        .data(couponService.updateCoupon(id, request))
                        .build()
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteCoupon(@PathVariable Long id) {
        couponService.deleteCoupon(id);
        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .success(true)
                        .message("Coupon deleted successfully.")
                        .build()
        );
    }
}
