package com.ecommerce.mapper;

import com.ecommerce.product.dto.CreateProductRequest;
import com.ecommerce.product.dto.ProductImageResponse;
import com.ecommerce.product.dto.ProductResponse;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.product.entity.ProductImageEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.Collections;
import java.util.List;

@Mapper(componentModel = "spring")
public interface ProductMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "seller", ignore = true)
    @Mapping(target = "inventory", ignore = true)
    @Mapping(target = "averageRating", ignore = true)
    @Mapping(target = "reviewCount", ignore = true)
    ProductEntity toEntity(CreateProductRequest request);

    @Mapping(source = "category.id", target = "categoryId")
    @Mapping(source = "category.name", target = "categoryName")
    @Mapping(source = "seller.id", target = "sellerId")
    @Mapping(source = "inventory.quantity", target = "quantity")
    @Mapping(expression = "java(entity.getSeller() != null ? (entity.getSeller().getFirstName() + (entity.getSeller().getLastName() != null ? \" \" + entity.getSeller().getLastName() : \"\")) : null)", target = "sellerName")
    @Mapping(target = "images", expression = "java(mapImages(entity.getImages()))")
    @Mapping(target = "imageDetails", expression = "java(mapImageDetails(entity.getImages()))")
    ProductResponse toResponse(ProductEntity entity);

    default List<String> mapImages(List<ProductImageEntity> images) {

        if (images == null) {
            return Collections.emptyList();
        }

        return images.stream()
                .map(ProductImageEntity::getImageUrl)
                .toList();
    }

    default List<ProductImageResponse> mapImageDetails(List<ProductImageEntity> images) {

        if (images == null) {
            return Collections.emptyList();
        }

        return images.stream()
                .map(img -> ProductImageResponse.builder()
                        .id(img.getId())
                        .imageUrl(img.getImageUrl())
                        .primary(Boolean.TRUE.equals(img.getPrimary()))
                        .build())
                .toList();
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "sku", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "seller", ignore = true)
    @Mapping(target = "inventory", ignore = true)
    @Mapping(target = "averageRating", ignore = true)
    @Mapping(target = "reviewCount", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(CreateProductRequest request, @MappingTarget ProductEntity entity);
}
