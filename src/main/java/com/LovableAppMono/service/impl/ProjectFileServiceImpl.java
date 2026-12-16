package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.project.FileContentResponse;
import com.LovableAppMono.dto.project.FileNode;
import com.LovableAppMono.dto.project.FileTreeResponse;
import com.LovableAppMono.entity.Project;
import com.LovableAppMono.entity.ProjectFile;
import com.LovableAppMono.entity.User;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.mapper.ProjectFileMapper;
import com.LovableAppMono.repository.ProjectFileRepository;
import com.LovableAppMono.repository.ProjectRepository;
import com.LovableAppMono.service.ProjectFileService;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
//import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectFileServiceImpl implements ProjectFileService {
    private final ProjectFileRepository projectFileRepository;
    private final ProjectRepository projectRepository;
    private final ProjectFileMapper projectFileMapper;

    private final MinioClient minioClient;

    @Value("${minio.project-bucket}")
    private String projectBucket;

    private static final String BUCKET_NAME = "projects";

    @Override
    public FileTreeResponse getFileTree(Long projectId) {
        List<ProjectFile> files = projectFileRepository.findByProjectId(projectId);

        List<FileNode> projectFileNodes= projectFileMapper.projectFileListToFileNodeList(files);
        return new FileTreeResponse(projectFileNodes);

    }

    @Override
    public FileContentResponse getFileContent(Long projectId, String path) {

        String cleanPath = path.startsWith("/") ? path.substring(1) : path;

        ProjectFile projectFile = projectFileRepository.findByProjectIdAndPath(projectId, cleanPath)
                .orElseThrow(() -> new ResourceNotFoundException("ProjectFile", projectId + ":" + cleanPath));

        String objectName = (projectFile.getMinioObjectKey() != null && !projectFile.getMinioObjectKey().isBlank())
                ? projectFile.getMinioObjectKey()
                : projectId + "/" + cleanPath;

        //String objectName= projectId + "/" + path;
        try( InputStream inputStream= minioClient.getObject(GetObjectArgs.builder()
                        .bucket(BUCKET_NAME)
                        .object(objectName)
                        .build()) ){

            String content= new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            return new FileContentResponse(path, content);
        }
        catch (io.minio.errors.ErrorResponseException e) {
            if (e.errorResponse() != null && "NoSuchKey".equals(e.errorResponse().code())) {
                log.warn("MinIO object missing for project={}, path={}, key={}; returning empty content",
                        projectId, cleanPath, objectName);
                // Or throw new ResourceNotFoundException("MinIOObject", objectName) if your UI expects 404
                return new FileContentResponse(path, "");
            }
            log.error("MinIO error reading file: {}/{}", projectId, path, e);
            throw new RuntimeException("Failed to read file content", e);
        }
        catch (Exception e) {
            log.error("Failed to read file: {}/{}", projectId, path, e);
            throw new RuntimeException("Failed to read file content", e);
        }

    }

    @Override
    @Transactional
    public void saveFile(Long projectId, String filePath, String fileContent) {
        log.info("Saving file: "+ filePath);

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project", projectId.toString()));

        String cleanpath= filePath.startsWith("/") ? filePath.substring(1) : filePath;
        String objectKey= projectId+ "/" + cleanpath;


        byte[] bytes= fileContent.getBytes(StandardCharsets.UTF_8);

        try(InputStream stream= new ByteArrayInputStream(bytes)){
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(projectBucket)
                            .object(objectKey)
                            .stream(stream,bytes.length, -1)
                            .contentType("text/plain")
                            .build() );

            ProjectFile projectFile= projectFileRepository.findByProjectIdAndPath(projectId, cleanpath)
                    .orElseGet(()-> ProjectFile.builder()
                            .project(project)
                            .path(cleanpath)
                            .minioObjectKey(objectKey)
                            .createdAt(Instant.now())
                            .build() );

            projectFile.setUpdatedAt(Instant.now());

            projectFileRepository.save(projectFile);



        }
        catch (Exception e) {
            throw new RuntimeException(e);
        }





        ///TODO save file content in minio
        ///TODO save file metadata in postgres

    }
}
