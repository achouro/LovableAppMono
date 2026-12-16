package com.LovableAppMono.service;

import com.LovableAppMono.dto.auth.UserProfileResponse;

public interface UserService {

     UserProfileResponse getProfile(Long userId);
}
