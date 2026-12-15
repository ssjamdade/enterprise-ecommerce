package com.ecommerce.product.repository;

import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.product.entity.ProductEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepo extends JpaRepository<ProductEntity, Long>,
        JpaSpecificationExecutor<ProductEntity> {

    boolean existsBySku(String sku);

    Page<ProductEntity> findAllBySellerId(Long sellerId, Pageable pageable);

    Page<ProductEntity> findBySeller(UserEntity currentUser, Pageable pageable);

    @EntityGraph(attributePaths = {"inventory", "category"})
    @Query("SELECT p FROM ProductEntity p WHERE p.seller.id = :sellerId ORDER BY p.id DESC")
    List<ProductEntity> findAllBySellerIdWithDetails(@Param("sellerId") Long sellerId);

    @EntityGraph(attributePaths = {"inventory", "category"})
    @Query("SELECT p FROM ProductEntity p ORDER BY p.id DESC")
    List<ProductEntity> findAllWithDetails();
}
