package com.ecommerce.product.service.impl;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.ecommerce.product.service.ImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class CloudinaryImageService implements ImageService {

    private final Cloudinary cloudinary;

    @Override
    public String upload(MultipartFile file) {
        return uploadToFolder(file, null);
    }

    @Override
    public List<String> uploadImages(MultipartFile[] files, String folder) {
        if (files == null || files.length == 0) {
            return List.of();
        }

        List<String> uploadedUrls = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                uploadedUrls.add(uploadToFolder(file, folder));
            }
        }
        return uploadedUrls;
    }

    private String uploadToFolder(MultipartFile file, String folder) {
        try {
            Map<String, Object> options = (folder != null && !folder.isBlank())
                    ? ObjectUtils.asMap("folder", folder)
                    : ObjectUtils.emptyMap();

            Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(), options);
            Object secureUrl = result.get("secure_url");
            if (secureUrl == null) {
                throw new RuntimeException("Cloudinary did not return a secure_url.");
            }
            return secureUrl.toString();
        } catch (IOException e) {
            throw new RuntimeException("Image upload failed.", e);
        }
    }

    @Override
    public void delete(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        try {
            String publicId = extractPublicId(imageUrl);
            if (!publicId.isBlank()) {
                cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            }
        } catch (Exception e) {
            log.warn("Unable to delete image from Cloudinary for url={}: {}", imageUrl, e.getMessage());
        }
    }

    private String extractPublicId(String imageUrl) {
        int uploadIdx = imageUrl.indexOf("/upload/");
        String path = (uploadIdx != -1)
                ? imageUrl.substring(uploadIdx + "/upload/".length())
                : imageUrl.substring(imageUrl.lastIndexOf("/") + 1);

        // Strip optional version prefix like v1700000000/
        if (path.matches("^v\\d+/.*")) {
            path = path.substring(path.indexOf("/") + 1);
        }

        int dotIdx = path.lastIndexOf(".");
        return (dotIdx != -1) ? path.substring(0, dotIdx) : path;
    }
}
