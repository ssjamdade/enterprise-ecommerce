package com.ecommerce.analytics.service;

import com.ecommerce.analytics.dto.AdminAnalyticsResponse;
import com.ecommerce.analytics.dto.SellerAnalyticsResponse;

public interface AnalyticsService {

    SellerAnalyticsResponse getSellerAnalytics();

    AdminAnalyticsResponse getAdminAnalytics();
}
