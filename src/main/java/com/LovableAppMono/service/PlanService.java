package com.LovableAppMono.service;

import com.LovableAppMono.dto.subscription.PlanResponse;

import java.util.List;

public interface PlanService {
    List<PlanResponse> getAllActivePlans();
}
