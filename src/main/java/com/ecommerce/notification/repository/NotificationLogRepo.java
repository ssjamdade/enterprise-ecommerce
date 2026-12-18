package com.ecommerce.notification.repository;

import com.ecommerce.notification.entity.NotificationLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationLogRepo extends JpaRepository<NotificationLogEntity, Long> {

    List<NotificationLogEntity> findTop50ByOrderByCreatedAtDesc();

    long countByStatus(String status);
}
