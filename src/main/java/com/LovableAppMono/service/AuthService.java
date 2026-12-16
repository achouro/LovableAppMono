package com.LovableAppMono.service;

import com.LovableAppMono.dto.auth.AuthResponse;
import com.LovableAppMono.dto.auth.LoginRequest;
import com.LovableAppMono.dto.auth.SignupRequest;

public interface AuthService {

     AuthResponse signup(SignupRequest request);

     AuthResponse login(LoginRequest request);
}
