package com.ecommerce.review.controller;

import com.ecommerce.common.response.ApiResponse;
import com.ecommerce.review.dto.CreateReviewRequest;
import com.ecommerce.review.dto.ProductReviewSummaryResponse;
import com.ecommerce.review.dto.ReviewResponse;
import com.ecommerce.review.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<ApiResponse<Page<ReviewResponse>>> getProductReviews(
            @PathVariable Long productId,
            @PageableDefault(size = 10) Pageable pageable) {

        return ResponseEntity.ok(
                ApiResponse.<Page<ReviewResponse>>builder()
                        .success(true)
                        .message("Product reviews fetched successfully.")
                        .data(reviewService.getReviewsForProduct(productId, pageable))
                        .build()
        );
    }

    @GetMapping("/products/{productId}/reviews/summary")
    public ResponseEntity<ApiResponse<ProductReviewSummaryResponse>> getProductReviewSummary(
            @PathVariable Long productId) {

        return ResponseEntity.ok(
                ApiResponse.<ProductReviewSummaryResponse>builder()
                        .success(true)
                        .message("Product review summary fetched successfully.")
                        .data(reviewService.getReviewSummary(productId))
                        .build()
        );
    }

    @PostMapping("/products/{productId}/reviews")
    public ResponseEntity<ApiResponse<ReviewResponse>> createReview(
            @PathVariable Long productId,
            @Valid @RequestBody CreateReviewRequest request) {

        return ResponseEntity.ok(
                ApiResponse.<ReviewResponse>builder()
                        .success(true)
                        .message("Review submitted successfully.")
                        .data(reviewService.createReview(productId, request))
                        .build()
        );
    }

    @PutMapping("/reviews/{reviewId}")
    public ResponseEntity<ApiResponse<ReviewResponse>> updateReview(
            @PathVariable Long reviewId,
            @Valid @RequestBody CreateReviewRequest request) {

        return ResponseEntity.ok(
                ApiResponse.<ReviewResponse>builder()
                        .success(true)
                        .message("Review updated successfully.")
                        .data(reviewService.updateReview(reviewId, request))
                        .build()
        );
    }

    @DeleteMapping("/reviews/{reviewId}")
    public ResponseEntity<ApiResponse<Void>> deleteReview(
            @PathVariable Long reviewId) {

        reviewService.deleteReview(reviewId);

        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .success(true)
                        .message("Review deleted successfully.")
                        .build()
        );
    }
}
