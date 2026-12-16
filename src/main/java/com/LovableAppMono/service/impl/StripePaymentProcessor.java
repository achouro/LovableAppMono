package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.subscription.CheckoutRequest;
import com.LovableAppMono.dto.subscription.CheckoutResponse;
import com.LovableAppMono.dto.subscription.PortalResponse;
import com.LovableAppMono.entity.Plan;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.enums.SubscriptionStatus;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.repository.PlanRepository;
import com.LovableAppMono.repository.UserRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.PaymentProcessor;
import com.LovableAppMono.service.SubscriptionService;
import com.stripe.exception.StripeException;
import com.stripe.model.Invoice;
import com.stripe.model.StripeObject;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

import static org.apache.commons.lang3.time.Instants.toInstant;

@Service
@Slf4j
@RequiredArgsConstructor
public class StripePaymentProcessor implements PaymentProcessor {

    private final AuthUtil authUtil;
    private final PlanRepository planRepository;
    private final UserRepository userRepository;
    private final SubscriptionService subscriptionService;

    @Value("${client.url}")
    private String frontendUrl;

    @Override
    public CheckoutResponse createCheckoutSessionUrl(CheckoutRequest request) {
        Plan plan = planRepository.findById(request.planId())
                .orElseThrow(() -> new ResourceNotFoundException("Plan", request.planId().toString()));

        Long userId = authUtil.getCurrentUserId();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

        var params = SessionCreateParams.builder()
                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setPrice(plan.getStripePriceId())
                                .setQuantity(1L)
                                .build())
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setSubscriptionData(
                        SessionCreateParams.SubscriptionData.builder()
                                .setBillingMode(SessionCreateParams.SubscriptionData.BillingMode.builder()
                                        .setType(SessionCreateParams.SubscriptionData.BillingMode.Type.FLEXIBLE)
                                        .build())
                                .putMetadata("user_id", userId.toString()).putMetadata("plan_id", plan.getId().toString())
                                .build())
                .setSuccessUrl(frontendUrl + "/success.html?session_id={CHECKOUT_SESSION_ID}")
                .setCancelUrl(frontendUrl + "/cancel.html")
                .putMetadata("user_id", userId.toString())
                .putMetadata("plan_id", plan.getId().toString());
        try {
            String stripeCustomerId = user.getStripeCustomerId();
            if (stripeCustomerId == null || stripeCustomerId.isEmpty()) {
                params.setCustomerEmail(user.getUsername());
            } else {
                params.setCustomer(stripeCustomerId);
            }

            Session session = Session.create(params.build());
            return new CheckoutResponse(session.getUrl());

        } catch (StripeException E) {
            throw new RuntimeException(E);
        }
    }

    @Override
    public PortalResponse openCustomerPortal() {
        Long userId = authUtil.getCurrentUserId();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

        String stripeCustomerId=user.getStripeCustomerId();

        if(stripeCustomerId==null || stripeCustomerId.isEmpty()){
            try {throw new BadRequestException("No Stripe customer ID found for user with ID:"+ userId); }
            catch (BadRequestException e) { throw new RuntimeException(e); }
        }

        try{
            var portalSession= com.stripe.model.billingportal.Session.create(
                    com.stripe.param.billingportal.SessionCreateParams.builder()
                            .setCustomer(stripeCustomerId)
                            .setReturnUrl(frontendUrl)
                            .build() );

            return new PortalResponse(portalSession.getUrl());
        }
        catch (StripeException e) { throw new RuntimeException(e);}

    }

    @Override
    public void handleWebhookEvent(String type, StripeObject stripeObject, Map<String, String> metadata) {

        log.debug("Handling stripe event: {}", type);

        switch (type){
            case "checkout.session.completed"   -> handleCheckoutSessionCompleted((Session) stripeObject, metadata);
            case "customer.subscription.updated"-> handleCustomerSubscriptionUpdated((Subscription) stripeObject);
            case "customer.subscription.deleted"-> handleCustomerSubscriptionDeleted((Subscription) stripeObject);
            case "invoice.paid"                 -> handleInvoicePaid((Invoice) stripeObject);
            case "invoice.payment_failed"       -> handleInvoicePaymentFailed((Invoice) stripeObject);
            default -> log.debug("Ignoring the event: {}", type);
        }

    }

    private void handleCheckoutSessionCompleted(Session session, Map<String, String> metadata) {
        if(session == null) {log.error("session object was null"); return; }

        Long userId=Long.parseLong(metadata.get("user_id"));
        Long planId=Long.parseLong(metadata.get("plan_id"));

        String subscriptionId= session.getSubscription();
        String customerId=session.getCustomer();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

        if(user.getStripeCustomerId()==null){
            user.setStripeCustomerId(customerId);
            userRepository.save(user);
        }

        subscriptionService.activateSubscription(userId, planId, subscriptionId, customerId);
    }

    private void handleCustomerSubscriptionUpdated(Subscription subscription)  {
        if (subscription == null) { log.error("subscription object was null inside handleCustomerSubscriptionDeleted"); return;}

        SubscriptionStatus status = mapStripeStatusToEnum(subscription.getStatus());

        if (status == null) { log.warn("Unknown status '{}' for subscription {}", subscription.getStatus(), subscription.getId());return;}

        SubscriptionItem item = subscription.getItems().getData().get(0);
        Instant periodStart = item.getCurrentPeriodStart() != null ? Instant.ofEpochSecond(item.getCurrentPeriodStart()) : null;
        Instant periodEnd = item.getCurrentPeriodEnd() != null ? Instant.ofEpochSecond(item.getCurrentPeriodEnd()) : null;

        if(item.getPrice()==null || item.getPrice().getId()==null){ return ;}
        Long planId=planRepository.findByStripePriceId(item.getPrice().getId()).map(Plan::getId).orElse(null);

        subscriptionService.updateSubscription(subscription.getId(), status, periodStart, periodEnd, subscription.getCancelAtPeriodEnd(), planId);

    }


    private void handleCustomerSubscriptionDeleted(Subscription subscription) {

        if (subscription == null) { log.error("subscription object was null inside handleCustomerSubscriptionDeleted"); return;}

        subscriptionService.cancelSubscription(subscription.getId());
    }


    private void handleInvoicePaid(Invoice invoice) {
        String subscriptionId = extractSubscriptionId(invoice);
        if(subscriptionId == null) return;

        try{
            Subscription subscription= Subscription.retrieve(subscriptionId);
            var item=subscription.getItems().getData().get(0);

            Instant periodStart = item.getCurrentPeriodStart() != null ? Instant.ofEpochSecond(item.getCurrentPeriodStart()) : null;
            Instant periodEnd = item.getCurrentPeriodEnd() != null ? Instant.ofEpochSecond(item.getCurrentPeriodEnd()) : null;

            subscriptionService.renewSubscriptionPeriod(subscriptionId, periodStart, periodEnd);
        }
        catch(StripeException e){ throw new RuntimeException(e);}
    }

    private void handleInvoicePaymentFailed(Invoice invoice) {

        String subscriptionId = extractSubscriptionId(invoice);
        if(subscriptionId == null) return;

        subscriptionService.markSubscriptionPastDue(subscriptionId);
    }


    private SubscriptionStatus mapStripeStatusToEnum(String status) {
        return switch (status) {
            case "active" -> SubscriptionStatus.ACTIVE;
            case "trialing" -> SubscriptionStatus.TRIAL;
            case "past_due", "unpaid", "paused", "incomplete_expired" -> SubscriptionStatus.PAST_DUE;
            case "canceled" -> SubscriptionStatus.CANCELLED;
            case "incomplete" -> SubscriptionStatus.INCOMPLETE;
            default -> {
                log.warn("Unmapped Stripe status: {}", status);
                yield null;
            }
        };
    }

    private String extractSubscriptionId(Invoice invoice) {
        var parent = invoice.getParent();
        if (parent == null) return null;

        var subDetails = parent.getSubscriptionDetails();
        if (subDetails == null) return null;

        return subDetails.getSubscription();
    }

}
