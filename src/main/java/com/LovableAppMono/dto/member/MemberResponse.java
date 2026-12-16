package com.LovableAppMono.dto.member;

import com.LovableAppMono.enums.ProjectRole;
import lombok.Data;

import java.time.Instant;


public record MemberResponse (
        Long userId,
        String username,
        String name,
        ProjectRole role,
        Instant invitedAt
) {}
