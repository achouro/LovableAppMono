package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.subscription.PlanResponse;
import com.LovableAppMono.entity.Plan;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper
public interface PlanMapper {
    PlanResponse planToPlanResponse(Plan plan);

    List<PlanResponse> plansToPlanResponses(List<Plan> plans);
}
