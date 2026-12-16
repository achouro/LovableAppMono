package com.LovableAppMono.dto.auth;

public record AuthResponse(
        String token,
        UserProfileResponse user
) {

}
