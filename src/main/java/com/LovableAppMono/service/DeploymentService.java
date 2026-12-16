package com.LovableAppMono.service;

import com.LovableAppMono.dto.deploy.DeployResponse;

public interface DeploymentService {
    DeployResponse deploy(Long projectId);
}
