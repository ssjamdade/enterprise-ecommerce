package com.ecommerce.product.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ImageService {
    String upload(MultipartFile file);

    void delete(String imageUrl);

    List<String> uploadImages(MultipartFile[] files, String products);
}
