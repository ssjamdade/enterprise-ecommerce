package com.ecommerce.review.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

@Getter
@Setter
@Builder
public class ProductReviewSummaryResponse {

    private BigDecimal averageRating;
    private Integer reviewCount;
    private Map<Integer, Long> ratingBreakdown;
    private Boolean canCurrentUserReview;
    private ReviewResponse myReview;
}
