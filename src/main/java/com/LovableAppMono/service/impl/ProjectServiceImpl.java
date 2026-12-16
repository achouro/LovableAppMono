package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.project.ProjectRequest;
import com.LovableAppMono.dto.project.ProjectResponse;
import com.LovableAppMono.dto.project.ProjectSummaryResponse;
import com.LovableAppMono.entity.Project;
import com.LovableAppMono.entity.ProjectMember;
import com.LovableAppMono.entity.ProjectMemberId;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.enums.ProjectRole;
import com.LovableAppMono.error.BadRequestException;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.mapper.ProjectMapper;
import com.LovableAppMono.repository.ProjectMemberRepository;
import com.LovableAppMono.repository.ProjectRepository;
import com.LovableAppMono.repository.UserRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.ProjectService;
import com.LovableAppMono.service.ProjectTemplateService;
import com.LovableAppMono.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {

    private final AuthUtil authUtil;
    private final ProjectRepository projectRepository;
    private final ProjectMapper projectMapper;
    private final UserRepository userRepository;
    private final ProjectMemberRepository projectMemberRepository;

    private final ProjectTemplateService projectTemplateService;
    private final SubscriptionService subscriptionService;

    @Override
    public List<ProjectSummaryResponse> getUserProjects() {
        Long userId= authUtil.getCurrentUserId();
        List<ProjectRepository.ProjectWithRole> projects= projectRepository.findAllAccessibleProjectsByUser( userId);
        return projects.stream()
                .map(project -> projectMapper.projectToProjectSummaryResponse(project.getProject(), project.getRole()))
                .toList();
    }

    @Override
    public ProjectSummaryResponse getUserProjectById(Long projectId) {
        Long userId= authUtil.getCurrentUserId();
        ProjectRepository.ProjectWithRole project= projectRepository.findAccessibleProjectByIdWithRole(projectId, userId)
                .orElseThrow(()->new BadRequestException("Project not found with ID:"+projectId.toString()));


        return projectMapper.projectToProjectSummaryResponse(project.getProject(), project.getRole());
    }

    @Override
    public ProjectResponse createProject(ProjectRequest request) {

        if(!subscriptionService.canCreateNewProject()) {throw new BadRequestException("User cannot create a New project with current Plan, Upgrade plan now.");}

        Long userId= authUtil.getCurrentUserId();

        User owner= userRepository.getReferenceById(userId);

        Project project=Project.builder()
                .name(request.name())
                .isPublic(false)
                .createdAt(Instant.now())
                .build();
        projectRepository.save(project);

        ProjectMemberId projectMemberId=new ProjectMemberId(project.getId(), owner.getId());

        ProjectMember projectMember=ProjectMember.builder()
                .id(projectMemberId)
                .user(owner)
                .project(project)
                .projectRole(ProjectRole.OWNER)
                .invitedAt(Instant.now())
                .acceptedAt(Instant.now())
                .build();
        projectMemberRepository.save(projectMember);

        projectTemplateService.initializeProjectFromTemplate(project.getId());

        return projectMapper.projectToProjectResponse(project); //, owner);
    }

    @Override
    public ProjectResponse updateProject(Long projectId, ProjectRequest request) {
        Long userId= authUtil.getCurrentUserId();
        Project project= projectRepository.findAccessibleProjectById(projectId, userId)
                .orElseThrow(()->new ResourceNotFoundException("Project",projectId.toString()));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId.toString()));

        project.setName(request.name());
        projectRepository.save(project);

        return projectMapper.projectToProjectResponse(project); //, user);
    }

    @Override
    public void softDelete(Long projectId) {
        Long userId= authUtil.getCurrentUserId();
        Project project= projectRepository.findAccessibleProjectById(projectId, userId)
                .orElseThrow(()->new ResourceNotFoundException("Project",projectId.toString()));

        project.setDeletedAt(Instant.now());
        projectRepository.save(project);


    }
}
