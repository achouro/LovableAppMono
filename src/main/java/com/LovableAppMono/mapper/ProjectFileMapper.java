package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.project.FileNode;
import com.LovableAppMono.entity.ProjectFile;
import org.mapstruct.Mapper;
import org.springframework.stereotype.Component;

import java.util.List;

@Mapper(componentModel="spring")
public interface ProjectFileMapper {

    List<FileNode> projectFileListToFileNodeList(List<ProjectFile> projectFileList);
}
