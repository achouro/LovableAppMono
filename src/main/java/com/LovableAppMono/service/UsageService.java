package com.LovableAppMono.service;

public interface UsageService {
    void recordTokenUsage(Long userId, int totalTokens);

    void checkDailyTokensUsage();
}
