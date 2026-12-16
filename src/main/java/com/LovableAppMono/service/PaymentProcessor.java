package com.LovableAppMono.service;

import com.LovableAppMono.dto.subscription.CheckoutRequest;
import com.LovableAppMono.dto.subscription.CheckoutResponse;
import com.LovableAppMono.dto.subscription.PortalResponse;
import com.stripe.model.StripeObject;

import java.util.Map;

public interface PaymentProcessor {
    CheckoutResponse createCheckoutSessionUrl(CheckoutRequest request);

    PortalResponse openCustomerPortal();

    void handleWebhookEvent(String type, StripeObject stripeObject, Map<String, String> metadata);
}
