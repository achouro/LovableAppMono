package com.LovableAppMono.service;

import com.LovableAppMono.dto.member.InviteMemberRequest;
import com.LovableAppMono.dto.member.MemberResponse;
import com.LovableAppMono.dto.member.UpdateMemberRoleRequest;
import jakarta.validation.Valid;

import java.util.List;

public interface ProjectMemberService {
    
    List<MemberResponse> getProjectMembers(Long projectId);

    MemberResponse inviteMember(Long projectId, @Valid InviteMemberRequest request);

    MemberResponse updateMemberRole(Long projectId, Long memberId, @Valid UpdateMemberRoleRequest request);

    void deleteMember(Long projectId, Long memberId);
}
