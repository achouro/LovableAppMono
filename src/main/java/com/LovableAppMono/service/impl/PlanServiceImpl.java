package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.subscription.PlanResponse;
import com.LovableAppMono.mapper.PlanMapper;
import com.LovableAppMono.repository.PlanRepository;
import com.LovableAppMono.service.PlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PlanServiceImpl implements PlanService {

    PlanRepository planRepository;
    PlanMapper planMapper;
    @Override
    public List<PlanResponse> getAllActivePlans() {

        return planRepository.findByActiveTrue() // or planRepository.findAll() if no 'active' column exists
                .stream()
                .map(planMapper::planToPlanResponse)
                .toList();
    }
}
