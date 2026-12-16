package com.LovableAppMono.dto.auth;

public record UserProfileResponse(
        Long id,
        String username,
        String name
) {
}
