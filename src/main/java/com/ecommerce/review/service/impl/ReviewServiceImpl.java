package com.ecommerce.review.service.impl;

import com.ecommerce.auth.entity.RoleEntity;
import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.common.exception.BadRequestException;
import com.ecommerce.common.exception.ResourceAlreadyExistsException;
import com.ecommerce.common.exception.ResourceNotFoundException;
import com.ecommerce.common.exception.UnauthorizedException;
import com.ecommerce.order.entity.OrderEntity;
import com.ecommerce.order.repo.OrderRepo;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.product.repository.ProductRepo;
import com.ecommerce.review.dto.CreateReviewRequest;
import com.ecommerce.review.dto.ProductReviewSummaryResponse;
import com.ecommerce.review.dto.ReviewResponse;
import com.ecommerce.review.entity.ProductReviewEntity;
import com.ecommerce.review.repository.ProductReviewRepo;
import com.ecommerce.review.service.ReviewService;
import com.ecommerce.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private final ProductReviewRepo reviewRepo;
    private final ProductRepo productRepo;
    private final OrderRepo orderRepo;
    private final SecurityUtils securityUtils;

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewResponse> getReviewsForProduct(Long productId, Pageable pageable) {
        if (!productRepo.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found.");
        }
        return reviewRepo.findByProductIdOrderByCreatedAtDesc(productId, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductReviewSummaryResponse getReviewSummary(Long productId) {
        ProductEntity product = productRepo.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        Map<Integer, Long> breakdown = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            breakdown.put(star, 0L);
        }

        for (Object[] row : reviewRepo.countRatingsByProductId(productId)) {
            if (row[0] != null && row[1] != null) {
                Integer star = ((Number) row[0]).intValue();
                Long count = ((Number) row[1]).longValue();
                breakdown.put(star, count);
            }
        }

        UserEntity currentUser = securityUtils.getCurrentUserOrNull();
        boolean actingAsSeller = securityUtils.isActingAsSeller();
        boolean canReview = false;
        ReviewResponse myReview = null;

        if (currentUser != null) {
            myReview = reviewRepo.findByProductIdAndUserId(productId, currentUser.getId())
                    .map(this::toResponse)
                    .orElse(null);

            if (!actingAsSeller && myReview == null) {
                canReview = orderRepo.hasUserPurchasedProductWithStatus(
                        currentUser.getId(),
                        productId,
                        OrderEntity.OrderStatus.DELIVERED
                );
            }
        }

        return ProductReviewSummaryResponse.builder()
                .averageRating(product.getAverageRating() != null ? product.getAverageRating() : BigDecimal.ZERO)
                .reviewCount(product.getReviewCount() != null ? product.getReviewCount() : 0)
                .ratingBreakdown(breakdown)
                .canCurrentUserReview(canReview)
                .myReview(myReview)
                .build();
    }

    @Override
    @Transactional
    public ReviewResponse createReview(Long productId, CreateReviewRequest request) {
        if (securityUtils.isActingAsSeller()) {
            throw new UnauthorizedException("Sellers cannot submit reviews while operating in Seller mode. Switch to Customer mode.");
        }

        ProductEntity product = productRepo.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        UserEntity currentUser = securityUtils.getCurrentUser();

        if (reviewRepo.existsByProductIdAndUserId(productId, currentUser.getId())) {
            throw new ResourceAlreadyExistsException("You have already reviewed this product. Please edit your existing review instead.");
        }

        boolean hasDeliveredOrder = orderRepo.hasUserPurchasedProductWithStatus(
                currentUser.getId(),
                productId,
                OrderEntity.OrderStatus.DELIVERED
        );

        if (!hasDeliveredOrder) {
            throw new BadRequestException("Only customers who have received this product (Delivered order) can submit a verified review.");
        }

        ProductReviewEntity review = ProductReviewEntity.builder()
                .product(product)
                .user(currentUser)
                .rating(request.getRating())
                .title(request.getTitle() != null ? request.getTitle().trim() : null)
                .comment(request.getComment().trim())
                .verifiedPurchase(true)
                .build();

        ProductReviewEntity saved = reviewRepo.saveAndFlush(review);
        recalculateProductRatingStats(product);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ReviewResponse updateReview(Long reviewId, CreateReviewRequest request) {
        if (securityUtils.isActingAsSeller()) {
            throw new UnauthorizedException("Sellers cannot edit reviews while operating in Seller mode. Switch to Customer mode.");
        }

        ProductReviewEntity review = reviewRepo.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found."));

        UserEntity currentUser = securityUtils.getCurrentUser();
        if (!review.getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedException("You are not authorized to edit this review.");
        }

        review.setRating(request.getRating());
        review.setTitle(request.getTitle() != null ? request.getTitle().trim() : null);
        review.setComment(request.getComment().trim());

        ProductReviewEntity saved = reviewRepo.saveAndFlush(review);
        recalculateProductRatingStats(review.getProduct());

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteReview(Long reviewId) {
        if (securityUtils.isActingAsSeller()) {
            throw new UnauthorizedException("Sellers are not permitted to delete reviews.");
        }

        ProductReviewEntity review = reviewRepo.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found."));

        UserEntity currentUser = securityUtils.getCurrentUser();
        boolean isActingAdmin = securityUtils.isActingAsAdmin()
                && currentUser.getRoles() != null
                && currentUser.getRoles().stream().anyMatch(r -> r.getName() == RoleEntity.Role.ROLE_ADMIN);

        if (!isActingAdmin && !review.getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedException("You are not authorized to delete this review.");
        }

        ProductEntity product = review.getProduct();
        reviewRepo.delete(review);
        reviewRepo.flush();

        recalculateProductRatingStats(product);
    }

    private void recalculateProductRatingStats(ProductEntity product) {
        List<Object[]> rows = reviewRepo.getRatingStatsByProductId(product.getId());
        BigDecimal avg = BigDecimal.ZERO;
        int count = 0;

        if (rows != null && !rows.isEmpty()) {
            Object[] stats = rows.get(0);
            if (stats[1] != null) {
                count = ((Number) stats[1]).intValue();
            }
            if (count > 0 && stats[0] != null) {
                avg = BigDecimal.valueOf(((Number) stats[0]).doubleValue())
                        .setScale(2, RoundingMode.HALF_UP);
            }
        }

        product.setAverageRating(avg);
        product.setReviewCount(count);
        productRepo.save(product);
    }

    private ReviewResponse toResponse(ProductReviewEntity entity) {
        UserEntity user = entity.getUser();
        String fullName = "Customer";
        if (user != null) {
            String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
            String last = user.getLastName() != null ? user.getLastName().trim() : "";
            String combined = (first + " " + last).trim();
            if (!combined.isEmpty()) {
                fullName = combined;
            }
        }

        return ReviewResponse.builder()
                .id(entity.getId())
                .productId(entity.getProduct().getId())
                .userId(user != null ? user.getId() : null)
                .reviewerName(fullName)
                .rating(entity.getRating())
                .title(entity.getTitle())
                .comment(entity.getComment())
                .verifiedPurchase(Boolean.TRUE.equals(entity.getVerifiedPurchase()))
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
