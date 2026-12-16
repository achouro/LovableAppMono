package com.LovableAppMono.service;

import com.LovableAppMono.dto.subscription.SubscriptionResponse;
import com.LovableAppMono.entity.Subscription;
import com.LovableAppMono.enums.SubscriptionStatus;

import java.time.Instant;
import java.util.Set;

public interface SubscriptionService {
    boolean canCreateNewProject();

    SubscriptionResponse getCurrentSubscription();

    void activateSubscription(Long userId, Long planId, String subscriptionId, String customerId);

    void updateSubscription(String subscriptionId, SubscriptionStatus status, Instant periodStart, Instant periodEnd, Boolean cancelAtPeriodEnd, Long planId);

    void cancelSubscription(String subscriptionId);

    void markSubscriptionPastDue(String gatewaySubscriptionId);

    void renewSubscriptionPeriod(String gatewaySubscriptionId, Instant periodStart, Instant periodEnd);
}
