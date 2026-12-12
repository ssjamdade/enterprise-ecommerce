package com.ecommerce.order.repo;

import com.ecommerce.order.entity.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderRepo extends JpaRepository<OrderEntity, Long> {

    List<OrderEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<OrderEntity> findAllByOrderByCreatedAtDesc();

    @Query("SELECT DISTINCT o FROM OrderEntity o JOIN o.items i JOIN i.product p WHERE p.seller.id = :sellerId ORDER BY o.createdAt DESC")
    List<OrderEntity> findOrdersBySellerId(@Param("sellerId") Long sellerId);

    List<OrderEntity> findByStatusAndPaymentStatusAndCreatedAtBefore(
            OrderEntity.OrderStatus status,
            OrderEntity.PaymentStatus paymentStatus,
            LocalDateTime cutoff
    );

    @Query("""
            SELECT CASE WHEN COUNT(o) > 0 THEN TRUE ELSE FALSE END
            FROM OrderEntity o
            JOIN o.items i
            WHERE o.user.id = :userId
              AND i.product.id = :productId
              AND o.status = :status
            """)
    boolean hasUserPurchasedProductWithStatus(
            @Param("userId") Long userId,
            @Param("productId") Long productId,
            @Param("status") OrderEntity.OrderStatus status
    );
}
