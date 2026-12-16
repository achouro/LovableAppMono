package com.LovableAppMono.controller;

import com.LovableAppMono.dto.subscription.*;
import com.LovableAppMono.service.PaymentProcessor;
import com.LovableAppMono.service.PlanService;
import com.LovableAppMono.service.SubscriptionService;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.StripeObject;
//import com.stripe.model.billingportal.Session;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Slf4j
@RequiredArgsConstructor
@RestController
public class BillingController {

    private final PlanService planService;
    private final SubscriptionService subscriptionService;
    private final PaymentProcessor paymentProcessor;

    @Value("${stripe.webhook.secret}")
    private String webhookSecret;

    @GetMapping("/api/plans")
    public ResponseEntity<List<PlanResponse>> getAllPlans(){
        return ResponseEntity.ok(planService.getAllActivePlans());
    }

    @GetMapping("/api/me/subscription")
    public ResponseEntity<SubscriptionResponse> getMySubscription(){
        return ResponseEntity.ok(subscriptionService.getCurrentSubscription());
    }

    @PostMapping("/api/payments/checkout")
    public ResponseEntity<CheckoutResponse> createCheckoutResponse(@RequestBody CheckoutRequest request) {
        return ResponseEntity.ok(paymentProcessor.createCheckoutSessionUrl(request));
    }

    @PostMapping("/api/payments/portal")
    public ResponseEntity<PortalResponse> createCustomerPortal() {
        return ResponseEntity.ok(paymentProcessor.openCustomerPortal());
    }

    @PostMapping("/webhooks/payment")
    public ResponseEntity<String> handlePaymentWebhook(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signatureHeader){
        try {

            Event event= Webhook.constructEvent(payload, signatureHeader, webhookSecret);
            EventDataObjectDeserializer deserializer=event.getDataObjectDeserializer();
            StripeObject stripeObject=null;

            if(deserializer.getObject().isPresent()){ stripeObject=deserializer.getObject().get();}
            else{
                try{
                    stripeObject=deserializer.deserializeUnsafe();
                    if (stripeObject==null){ log.warn("Failed to deserialize webhook object for event:"+event.getType());
                                              return ResponseEntity.ok().build();}
                }
                catch (Exception e){log.error("Unsafe deserialization failed for event:"+event.getType()+e.getMessage());}
            }

            Map<String, String> metadata= new HashMap<>();

            if(stripeObject instanceof Session session){
                metadata=session.getMetadata(); }

            paymentProcessor.handleWebhookEvent(event.getType(), stripeObject, metadata);

            return ResponseEntity.ok().build();

        }
        catch (SignatureVerificationException e){ throw new RuntimeException(e);}
    }



}
