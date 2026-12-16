package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.project.ProjectResponse;
import com.LovableAppMono.dto.project.ProjectSummaryResponse;
import com.LovableAppMono.entity.Project;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.enums.ProjectRole;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel="spring")
public interface ProjectMapper {

//    @Mapping(target = "id", source = "project.id")
//    @Mapping(target = "name", source = "project.name")
//    @Mapping(target = "createdAt", source = "project.createdAt")
//    @Mapping(target = "updatedAt", source = "project.updatedAt")
//    @Mapping(target = "owner", source = "owner")
    ProjectResponse projectToProjectResponse(Project project); //, User owner);

    ProjectSummaryResponse projectToProjectSummaryResponse(Project project, ProjectRole projectRole);

    List<ProjectSummaryResponse> listOfProjectToListOfProjectSummaryResponse(List<Project> projects);

}
