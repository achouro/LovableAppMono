package com.LovableAppMono.controller;

import com.LovableAppMono.dto.project.FileContentResponse;
import com.LovableAppMono.dto.project.FileNode;
import com.LovableAppMono.dto.project.FileTreeResponse;
import com.LovableAppMono.dto.project.SaveFileRequest;
import com.LovableAppMono.service.ProjectFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequiredArgsConstructor
@RequestMapping("/api/projects/{projectId}/files")
public class FileController {

    private final ProjectFileService projectFileService;

    @GetMapping
    @PreAuthorize("@security.canViewProject(#projectId)")
    public ResponseEntity<FileTreeResponse> getFileTree(@PathVariable Long projectId) {
        return ResponseEntity.ok(projectFileService.getFileTree(projectId));
    }

    @GetMapping("/content")
    @PreAuthorize("@security.canViewProject(#projectId)")
    public ResponseEntity<FileContentResponse> getFile(
            @PathVariable Long projectId,
            @RequestParam String path) {
        return ResponseEntity.ok(projectFileService.getFileContent(projectId, path));
    }

    @PutMapping("/content")
    @PreAuthorize("@security.canViewProject(#projectId)")
    public ResponseEntity<Void> saveFile(
            @PathVariable Long projectId,
            @RequestParam(required = false) String path,
            @RequestBody SaveFileRequest request) {
        String targetPath = (request != null && request.path() != null && !request.path().isBlank())
                ? request.path()
                : path;
        String content = request != null && request.content() != null ? request.content() : "";
        projectFileService.saveFile(projectId, targetPath, content);
        return ResponseEntity.noContent().build();
    }

}
