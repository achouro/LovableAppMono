package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.subscription.SubscriptionResponse;
import com.LovableAppMono.entity.Plan;
import com.LovableAppMono.entity.Subscription;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.enums.SubscriptionStatus;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.mapper.SubscriptionMapper;
import com.LovableAppMono.repository.PlanRepository;
import com.LovableAppMono.repository.ProjectMemberRepository;
import com.LovableAppMono.repository.SubscriptionRepository;
import com.LovableAppMono.repository.UserRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.SubscriptionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;


import java.time.Instant;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class SubscriptionServiceImpl implements SubscriptionService {
    private final ProjectMemberRepository projectMemberRepository;

    private final AuthUtil authUtil;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionMapper subscriptionMapper;
    private final UserRepository userRepository;
    private final PlanRepository planRepository;

    private final Integer FREE_TIER_PROJECTS_ALLOWED = 100;

    @Override
    public boolean canCreateNewProject() {
        Long userId= authUtil.getCurrentUserId();
        SubscriptionResponse subscriptionResponse= getCurrentSubscription();

        int projectsOwnedCount=projectMemberRepository.countProjectsOwnedByUser(userId);

        if(subscriptionResponse.plan()==null){ return projectsOwnedCount<FREE_TIER_PROJECTS_ALLOWED;}
        return projectsOwnedCount<subscriptionResponse.plan().maxProjects();
    }

    @Override
    public SubscriptionResponse getCurrentSubscription() {

        Long userId=authUtil.getCurrentUserId();

        Set<SubscriptionStatus> statusSet= Set.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.TRIAL, SubscriptionStatus.PAST_DUE);
        Subscription subscription=subscriptionRepository.findByUserIdAndStatusIn(userId, statusSet)
                                                        .orElse(new Subscription());

        return subscriptionMapper.subscriptiontoSubscriptionResponse(subscription);
    }
    @Override
    public void activateSubscription(Long userId, Long planId, String subscriptionId, String customerId) {
        boolean exists=subscriptionRepository.existsByStripeSubscriptionId(subscriptionId);
        if(exists){return;}

        //Long userId= authUtil.getCurrentUserId();
        User user=userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

        Plan plan=planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan", planId.toString()));

        Subscription subscription=Subscription.builder()
                .user(user)
                .plan(plan)
                .stripeSubscriptionId(subscriptionId)
                .status(SubscriptionStatus.INCOMPLETE)
                .build();

        subscriptionRepository.save(subscription);


    }

    @Override
    @Transactional
    public void updateSubscription(String gatewaySubscriptionId, SubscriptionStatus status, Instant periodStart,
                                   Instant periodEnd, Boolean cancelAtPeriodEnd, Long planId) {

        Subscription subscription=subscriptionRepository.findByStripeSubscriptionId(gatewaySubscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", gatewaySubscriptionId));

        boolean hasSubscriptionUpdated=false;

        if (status != null && status != subscription.getStatus()) {
            subscription.setStatus(status);
            hasSubscriptionUpdated = true;}

        if(periodStart!=null && !periodStart.equals(subscription.getCurrentPeriodStart())){
            subscription.setCurrentPeriodStart(periodStart);
            hasSubscriptionUpdated=true; }

        if(periodEnd!=null && !periodEnd.equals(subscription.getCurrentPeriodEnd())){
            subscription.setCurrentPeriodEnd(periodEnd);
            hasSubscriptionUpdated=true; }

        if(cancelAtPeriodEnd != null && !cancelAtPeriodEnd.equals(subscription.getCancelAtPeriodEnd())) {
            subscription.setCancelAtPeriodEnd(cancelAtPeriodEnd);
            hasSubscriptionUpdated = true;}


        if(planId != null && !planId.equals(subscription.getPlan().getId())) {
            Plan newPlan = planRepository.findById(planId)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan", planId.toString()));

            subscription.setPlan(newPlan);
            hasSubscriptionUpdated = true;
        }
        if(hasSubscriptionUpdated) {
            log.debug("Subscription has been updated: {}", gatewaySubscriptionId);
            subscriptionRepository.save(subscription);
        }
    }


    @Override
    public void cancelSubscription(String subscriptionId) {

        Subscription subscription=subscriptionRepository.findByStripeSubscriptionId(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId.toString()));
        subscription.setStatus(SubscriptionStatus.CANCELLED);
        subscriptionRepository.save(subscription);
    }

    @Override
    public void markSubscriptionPastDue(String gatewaySubscriptionId) {
        Subscription subscription=subscriptionRepository.findByStripeSubscriptionId(gatewaySubscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", gatewaySubscriptionId.toString()));

        if(subscription.getStatus()==SubscriptionStatus.PAST_DUE){
            log.debug("Subscription is already past due, gatewaySubscriptionId: {}", gatewaySubscriptionId);
            return;
        }
        subscription.setStatus(SubscriptionStatus.PAST_DUE);
        subscriptionRepository.save(subscription);
    }

    @Override
    public void renewSubscriptionPeriod(String gatewaySubscriptionId, Instant periodStart, Instant periodEnd) {

        Subscription subscription=subscriptionRepository.findByStripeSubscriptionId(gatewaySubscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", gatewaySubscriptionId.toString()));

        Instant newStart= periodStart !=null ? periodStart : subscription.getCurrentPeriodEnd();

        subscription.setCurrentPeriodStart(newStart);
        subscription.setCurrentPeriodEnd(periodEnd);

        if(subscription.getStatus()==SubscriptionStatus.PAST_DUE || subscription.getStatus()==SubscriptionStatus.INCOMPLETE){
            subscription.setStatus(SubscriptionStatus.ACTIVE);
        }
        subscriptionRepository.save(subscription);

    }
}
