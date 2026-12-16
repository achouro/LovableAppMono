package com.LovableAppMono.service;

import com.LovableAppMono.dto.project.ProjectRequest;
import com.LovableAppMono.dto.project.ProjectResponse;
import com.LovableAppMono.dto.project.ProjectSummaryResponse;
import jakarta.validation.Valid;

import java.util.List;

public interface ProjectService {
    
    List<ProjectSummaryResponse> getUserProjects();

    ProjectSummaryResponse getUserProjectById(Long id);

    ProjectResponse createProject(@Valid ProjectRequest request);

    ProjectResponse updateProject(Long id, @Valid ProjectRequest request);

    void softDelete(Long id);
}
