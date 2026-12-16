package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.subscription.PlanResponse;
import com.LovableAppMono.dto.subscription.SubscriptionResponse;
import com.LovableAppMono.entity.UsageLog;

import com.LovableAppMono.repository.UsageLogRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.SubscriptionService;
import com.LovableAppMono.service.UsageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Slf4j
public class UsageServiceImpl implements UsageService {

    private final UsageLogRepository usageLogRepository;
    private final AuthUtil authUtil;
    private final SubscriptionService subscriptionService;
    @Override
    public void recordTokenUsage(Long userId, int actualTokens) {

        LocalDate today= LocalDate.now();

        UsageLog todayLog= usageLogRepository.findByUserIdAndDate(userId, today)
                .orElseGet(()->createNewDailyLog(userId, today));

        todayLog.setTokensUsed(todayLog.getTokensUsed() + actualTokens);

        usageLogRepository.save(todayLog);

    }

    @Override
    public void checkDailyTokensUsage() {

        Long userId= authUtil.getCurrentUserId();

        SubscriptionResponse subscriptionResponse= subscriptionService.getCurrentSubscription();
        PlanResponse planResponse=subscriptionResponse.plan();

        LocalDate today= LocalDate.now();

        UsageLog todayLog= usageLogRepository.findByUserIdAndDate(userId, today)
                .orElseGet(()->createNewDailyLog(userId, today));

        if(planResponse.unlimitedAi()) return;

        int currentUsage= todayLog.getTokensUsed();
        int limit= planResponse.maxTokensPerDay();

        if( currentUsage>= limit){
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Daily tokens usage limit reached. Upgrade for more.");
        }


    }


    private UsageLog createNewDailyLog(Long userId, LocalDate date) {

        UsageLog newLog= UsageLog.builder()
                .userId(userId)
                .date(date)
                .tokensUsed(0)
                .build();
        return  usageLogRepository.save(newLog);
    }
}
