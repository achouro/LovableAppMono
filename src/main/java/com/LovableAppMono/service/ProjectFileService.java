package com.LovableAppMono.service;

import com.LovableAppMono.dto.project.FileContentResponse;
import com.LovableAppMono.dto.project.FileNode;
import com.LovableAppMono.dto.project.FileTreeResponse;

import java.net.FileNameMap;
import java.util.List;

public interface ProjectFileService {

    FileTreeResponse getFileTree(Long projectId);

    FileContentResponse getFileContent(Long projectId, String path);

    void saveFile(Long projectId, String filePath, String fileContent);
}
