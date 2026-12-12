package com.ecommerce.review.service;

import com.ecommerce.review.dto.CreateReviewRequest;
import com.ecommerce.review.dto.ProductReviewSummaryResponse;
import com.ecommerce.review.dto.ReviewResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReviewService {

    Page<ReviewResponse> getReviewsForProduct(Long productId, Pageable pageable);

    ProductReviewSummaryResponse getReviewSummary(Long productId);

    ReviewResponse createReview(Long productId, CreateReviewRequest request);

    ReviewResponse updateReview(Long reviewId, CreateReviewRequest request);

    void deleteReview(Long reviewId);
}
