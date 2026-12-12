package com.ecommerce.review.repository;

import com.ecommerce.review.entity.ProductReviewEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductReviewRepo extends JpaRepository<ProductReviewEntity, Long> {

    @EntityGraph(attributePaths = {"user"})
    Page<ProductReviewEntity> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Optional<ProductReviewEntity> findByProductIdAndUserId(Long productId, Long userId);

    boolean existsByProductIdAndUserId(Long productId, Long userId);

    @Query("SELECT r.rating, COUNT(r) FROM ProductReviewEntity r WHERE r.product.id = :productId GROUP BY r.rating")
    List<Object[]> countRatingsByProductId(@Param("productId") Long productId);

    @Query("SELECT COALESCE(AVG(r.rating), 0), COUNT(r) FROM ProductReviewEntity r WHERE r.product.id = :productId")
    List<Object[]> getRatingStatsByProductId(@Param("productId") Long productId);
}
