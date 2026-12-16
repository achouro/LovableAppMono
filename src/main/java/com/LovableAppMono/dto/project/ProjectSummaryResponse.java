package com.LovableAppMono.dto.project;

import com.LovableAppMono.enums.ProjectRole;

import java.time.Instant;

public record ProjectSummaryResponse (
        Long id,
        String name,
        Instant createdAt,
        Instant updatedAt,
        ProjectRole role

){}
