package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.member.MemberResponse;
import com.LovableAppMono.entity.ProjectMember;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ProjectMemberMapper {

    @Mapping(target="userId", source="user.id")
    @Mapping(target="username", source="user.username")
    @Mapping(target="name", source="user.name")
    @Mapping(target="role", source="projectRole")
    MemberResponse projectMemberToMemberResponse(ProjectMember projectMember);
}
