package com.ecommerce.product.service.impl;

import com.ecommerce.auth.entity.RoleEntity;
import com.ecommerce.auth.entity.UserEntity;
import com.ecommerce.category.entity.CategoryEntity;
import com.ecommerce.category.repository.CategoryRepo;
import com.ecommerce.common.exception.ResourceAlreadyExistsException;
import com.ecommerce.common.exception.ResourceNotFoundException;
import com.ecommerce.common.exception.UnauthorizedException;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.product.dto.CreateProductRequest;
import com.ecommerce.product.dto.ProductFilterRequest;
import com.ecommerce.product.dto.ProductResponse;
import com.ecommerce.product.entity.InventoryEntity;
import com.ecommerce.product.entity.ProductEntity;
import com.ecommerce.product.entity.ProductImageEntity;
import com.ecommerce.product.repository.ProductImageRepo;
import com.ecommerce.product.repository.ProductRepo;
import com.ecommerce.product.service.ImageService;
import com.ecommerce.product.service.ProductService;
import com.ecommerce.product.specification.ProductSpecification;
import com.ecommerce.security.SecurityUtils;
import com.ecommerce.seller.service.SellerKycService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepo productRepository;
    private final CategoryRepo categoryRepository;
    private final ProductMapper productMapper;
    private final ImageService imageService;
    private final ProductImageRepo productImageRepo;
    private final SecurityUtils securityUtils;
    private final SellerKycService sellerKycService;

    @Override
    @Transactional
    public ProductResponse create(CreateProductRequest request) {

        if (productRepository.existsBySku(request.getSku().trim())) {
            throw new ResourceAlreadyExistsException("SKU already exists.");
        }

        if (!sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only verified sellers with approved KYC can list products. Please submit and complete your KYC verification first.");
        }

        CategoryEntity category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        UserEntity currentUser = securityUtils.getCurrentUser();

        ProductEntity product = productMapper.toEntity(request);
        if (product.getActive() == null) {
            product.setActive(true);
        }
        product.setCategory(category);
        product.setSeller(currentUser);

        InventoryEntity inventory = InventoryEntity.builder()
                .product(product)
                .quantity(request.getQuantity())
                .build();

        product.setInventory(inventory);

        productRepository.save(product);

        return productMapper.toResponse(product);
    }

    @Override
    @Transactional
    public ProductResponse update(Long id, CreateProductRequest request) {
        ProductEntity product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        if (!sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only verified sellers can update products.");
        }

        UserEntity currentUser = securityUtils.getCurrentUser();
        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleEntity.Role.ROLE_ADMIN);

        if (!isAdmin && (product.getSeller() == null || !product.getSeller().getId().equals(currentUser.getId()))) {
            throw new UnauthorizedException("You are not authorized to edit this product.");
        }

        CategoryEntity category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        productMapper.updateEntity(request, product);
        product.setCategory(category);
        if (product.getActive() == null) {
            product.setActive(true);
        }

        if (product.getInventory() != null) {
            product.getInventory().setQuantity(request.getQuantity());
        } else {
            InventoryEntity inventory = InventoryEntity.builder()
                    .product(product)
                    .quantity(request.getQuantity())
                    .build();
            product.setInventory(inventory);
        }

        productRepository.save(product);

        return productMapper.toResponse(product);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        ProductEntity product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        UserEntity currentUser = securityUtils.getCurrentUser();
        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleEntity.Role.ROLE_ADMIN);

        if (!isAdmin && (product.getSeller() == null || !product.getSeller().getId().equals(currentUser.getId()))) {
            throw new UnauthorizedException("You are not authorized to delete this product.");
        }

        try {
            productRepository.delete(product);
            productRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            // If historical orders reference this product, soft-delete by deactivating it
            product.setActive(false);
            productRepository.save(product);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        ProductEntity product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        return productMapper.toResponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> getAll(Pageable pageable) {
        return productRepository.findAll(pageable)
                .map(productMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> search(ProductFilterRequest request, Pageable pageable) {
        return productRepository
                .findAll(ProductSpecification.filter(request), pageable)
                .map(productMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> getMyProducts(Pageable pageable) {
        UserEntity currentUser = securityUtils.getCurrentUser();
        return productRepository.findBySeller(currentUser, pageable)
                .map(productMapper::toResponse);
    }

    @Override
    @Transactional
    public ProductResponse uploadImages(Long productId, MultipartFile[] files) {

        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        verifyProductOwnership(product, "You are not authorized to upload images for this product.");

        List<String> imageUrls = imageService.uploadImages(files, "products");
        boolean hasPrimary = product.getImages().stream()
                .anyMatch(img -> Boolean.TRUE.equals(img.getPrimary()));

        for (int i = 0; i < imageUrls.size(); i++) {
            ProductImageEntity imageEntity = ProductImageEntity.builder()
                    .imageUrl(imageUrls.get(i))
                    .primary(!hasPrimary && i == 0)
                    .product(product)
                    .build();
            product.getImages().add(imageEntity);
        }

        productRepository.save(product);

        return productMapper.toResponse(product);
    }

    @Override
    @Transactional
    public void deleteImage(Long imageId) {
        ProductImageEntity image = productImageRepo.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Image not found."));

        ProductEntity product = image.getProduct();
        verifyProductOwnership(product, "You are not authorized to delete this product image.");

        boolean wasPrimary = Boolean.TRUE.equals(image.getPrimary());
        imageService.delete(image.getImageUrl());

        product.getImages().remove(image);
        productImageRepo.delete(image);

        if (wasPrimary && !product.getImages().isEmpty()) {
            product.getImages().get(0).setPrimary(true);
        }

        productRepository.save(product);
    }

    @Override
    @Transactional
    public void setPrimaryImage(Long imageId) {
        ProductImageEntity image = productImageRepo.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Image not found."));

        ProductEntity product = image.getProduct();
        verifyProductOwnership(product, "You are not authorized to update this product's primary image.");

        product.getImages().forEach(img -> img.setPrimary(false));
        image.setPrimary(true);

        productRepository.save(product);
    }

    @Override
    @Transactional
    public ProductResponse updateStock(Long productId, Integer quantity) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found."));

        verifyProductOwnership(product, "You are not authorized to update stock for this product.");

        if (!sellerKycService.isCurrentUserApprovedSeller()) {
            throw new UnauthorizedException("Only verified sellers can update product inventory.");
        }

        if (product.getInventory() != null) {
            product.getInventory().setQuantity(quantity);
        } else {
            InventoryEntity inventory = InventoryEntity.builder()
                    .product(product)
                    .quantity(quantity)
                    .build();
            product.setInventory(inventory);
        }

        return productMapper.toResponse(productRepository.save(product));
    }

    private void verifyProductOwnership(ProductEntity product, String errorMessage) {
        UserEntity currentUser = securityUtils.getCurrentUser();
        boolean isAdmin = currentUser.getRoles() != null && currentUser.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleEntity.Role.ROLE_ADMIN);

        if (!isAdmin && (product.getSeller() == null || !product.getSeller().getId().equals(currentUser.getId()))) {
            throw new UnauthorizedException(errorMessage);
        }
    }
}
