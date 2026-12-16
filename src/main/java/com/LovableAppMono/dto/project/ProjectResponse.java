package com.LovableAppMono.dto.project;

import com.LovableAppMono.dto.auth.UserProfileResponse;
import com.LovableAppMono.enums.ProjectRole;

import java.time.Instant;

public record ProjectResponse (

        Long id,
        String name,
        Instant createdAt,
        Instant updatedAt,
        UserProfileResponse owner

){}