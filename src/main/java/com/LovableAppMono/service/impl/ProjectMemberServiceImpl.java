package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.member.InviteMemberRequest;
import com.LovableAppMono.dto.member.MemberResponse;
import com.LovableAppMono.dto.member.UpdateMemberRoleRequest;
import com.LovableAppMono.entity.Project;
import com.LovableAppMono.entity.ProjectMember;
import com.LovableAppMono.entity.ProjectMemberId;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.error.BadRequestException;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.mapper.ProjectMemberMapper;
import com.LovableAppMono.repository.ProjectMemberRepository;
import com.LovableAppMono.repository.ProjectRepository;
import com.LovableAppMono.repository.UserRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.ProjectMemberService;
import jakarta.transaction.Transactional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ProjectMemberServiceImpl implements ProjectMemberService {

    ProjectMemberRepository projectMemberRepository;
    ProjectRepository projectRepository;
    UserRepository userRepository;

    ProjectMemberMapper projectMemberMapper;
    AuthUtil authUtil;

    @Override
    @PreAuthorize("@security.canViewMembers(#projectId)")
    public List<MemberResponse> getProjectMembers(Long projectId) {
        return projectMemberRepository.findByIdProjectId(projectId)
                .stream()
                .map(projectMember -> projectMemberMapper.projectMemberToMemberResponse(projectMember))
                .toList();

    }

    @Override
    @PreAuthorize("@security.canManageMembers(#projectId)")
    public MemberResponse inviteMember(Long projectId, InviteMemberRequest request) {

        Long userId= authUtil.getCurrentUserId();
        Project project= projectRepository.findAccessibleProjectById(projectId, userId)
                .orElseThrow(()->new BadRequestException("Project with ID: %d is not available or is not accessible to user with ID: %d".formatted(projectId, userId)));

        User invitee= userRepository.findByEmail(request.username()).orElseThrow(()->new RuntimeException("User not found with username: "+request.username()));

        if (invitee.getId().equals(userId)) { throw new RuntimeException("Cannot self invite."); }

        ProjectMemberId projectMemberId= new ProjectMemberId(projectId, invitee.getId());

        ProjectMember projectMember= ProjectMember.builder()
                                        .id(projectMemberId)
                                        .project(project)
                                        .user(invitee)
                                        .projectRole(request.role())
                                        .invitedAt(Instant.now())
                                        .build();

        projectMemberRepository.save(projectMember);

        return projectMemberMapper.projectMemberToMemberResponse(projectMember);
    }

    @Override
    @PreAuthorize("@security.canManageMembers(#projectId)")
    public MemberResponse updateMemberRole(Long projectId, Long memberId, UpdateMemberRoleRequest request) {

        Long userId= authUtil.getCurrentUserId();
        Project project= projectRepository.findAccessibleProjectById(projectId, userId)
                .orElseThrow(()->new BadRequestException("Project with ID: %d is not available or is not accessible to user with ID: %d".formatted(projectId, userId)));

        ProjectMemberId projectMemberId= new ProjectMemberId(projectId, memberId);

        ProjectMember projectMember= projectMemberRepository.findById(projectMemberId).orElseThrow(()->new ResourceNotFoundException("Project member does not exists with ID:", projectMemberId.toString()));

        projectMember.setProjectRole(request.role());

        projectMemberRepository.save(projectMember);

        return projectMemberMapper.projectMemberToMemberResponse(projectMember);
    }

    @Override
    @PreAuthorize("@security.canManageMembers(#projectId)")
    public void deleteMember(Long projectId, Long memberId) {

        Long userId= authUtil.getCurrentUserId();
        Project project= projectRepository.findAccessibleProjectById(projectId, userId)
                .orElseThrow(()->new BadRequestException("Project with ID: %d is not available or is not accessible to user with ID: %d".formatted(projectId, userId)));

        ProjectMemberId projectMemberId= new ProjectMemberId(projectId, memberId);

        if(!projectMemberRepository.existsById(projectMemberId)){throw new ResourceNotFoundException("Project member does not exists with ID:", projectMemberId.toString()); }

        projectMemberRepository.deleteById(projectMemberId);
    }
}
