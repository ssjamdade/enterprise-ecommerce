package com.ecommerce.order.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCleanupScheduler {

    private final OrderService orderService;

    /**
     * Every 5 minutes, release reserved inventory for unpaid PENDING orders older than 30 minutes.
     */
    @Scheduled(fixedDelay = 300_000)
    public void cleanupExpiredUnpaidOrders() {
        int released = orderService.releaseExpiredUnpaidOrders();
        if (released > 0) {
            log.info("OrderCleanupScheduler auto-cancelled {} expired unpaid order(s) and released reserved stock.", released);
        }
    }
}
