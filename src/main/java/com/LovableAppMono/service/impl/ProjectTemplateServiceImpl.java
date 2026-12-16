package com.LovableAppMono.service.impl;

import com.LovableAppMono.entity.Project;
import com.LovableAppMono.entity.ProjectFile;
import com.LovableAppMono.error.ResourceNotFoundException;
import com.LovableAppMono.mapper.ProjectFileMapper;
import com.LovableAppMono.repository.ChatSessionRepository;
import com.LovableAppMono.repository.ProjectFileRepository;
import com.LovableAppMono.repository.ProjectRepository;
import com.LovableAppMono.repository.UserRepository;
import com.LovableAppMono.security.AuthUtil;
import com.LovableAppMono.service.ProjectFileService;
import com.LovableAppMono.service.ProjectTemplateService;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import io.minio.*;
import io.minio.errors.*;
import io.minio.messages.Item;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.Resource;

@RequiredArgsConstructor
@Service
@Slf4j
public class ProjectTemplateServiceImpl implements ProjectTemplateService {

    private final ProjectFileRepository projectFileRepository;
    private final ProjectRepository projectRepository;
    private final ProjectFileMapper projectFileMapper;

    private final MinioClient minioClient;


    private static final String TARGET_BUCKET = "projects";
    private static final String TEMPLATE_BUCKET = "starter-projects";
    private static final String TEMPLATE_NAME = "react-vite-tailwind-daisyui-starter";


    @Override
    public void initializeProjectFromTemplate(Long projectId) {


        Project project =   projectRepository.findById(projectId)
                .orElseThrow(()-> new ResourceNotFoundException("Project", projectId.toString()));

        try{

            Iterable<Result<Item>> results= minioClient.listObjects(ListObjectsArgs.builder()
                    .bucket(TEMPLATE_BUCKET)
                    .prefix(TEMPLATE_NAME +"/")
                    .recursive(true)
                    .build());

            List<ProjectFile> filesToSave= new ArrayList<>();

            for (Result<Item> result : results){

                Item item= result.get();
                String sourceKey= item.objectName();

                if (item.isDir() || sourceKey.endsWith("/")) { continue; }

                String cleanPath=sourceKey.replaceFirst(TEMPLATE_NAME+ "/", "");

                String destinationKey= projectId + "/" + cleanPath;

                minioClient.copyObject(CopyObjectArgs.builder()
                                .bucket(TARGET_BUCKET)
                                .object(destinationKey)
                                .source(CopySource.builder()
                                        .bucket(TEMPLATE_BUCKET)
                                        .object(sourceKey)
                                        .build())
                        .build());

                ProjectFile projectFile=ProjectFile.builder()
                        .project(project)
                        .path(cleanPath)
                        .minioObjectKey(destinationKey)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build();

                filesToSave.add(projectFile);

            }

            projectFileRepository.saveAll(filesToSave);
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize project from template", e);
        }


    }


    @PostConstruct
    public void seedTemplateIfMissing() {
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(TEMPLATE_BUCKET).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(TEMPLATE_BUCKET).build());
            }

            Iterable<Result<Item>> existing = minioClient.listObjects(ListObjectsArgs.builder()
                    .bucket(TEMPLATE_BUCKET)
                    .prefix(TEMPLATE_NAME + "/")
                    .maxKeys(1)
                    .build());

            if (existing.iterator().hasNext()) {
                return;
            }

            log.info("Seeding starter template '{}' into MinIO bucket '{}'", TEMPLATE_NAME, TEMPLATE_BUCKET);
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources("classpath:templates/" + TEMPLATE_NAME + "/**");

            for (Resource resource : resources) {
                if (!resource.exists() || !resource.isReadable()) continue;

                String urlPath = resource.getURL().getPath();
                int idx = urlPath.indexOf(TEMPLATE_NAME + "/");
                if (idx == -1 || urlPath.endsWith("/")) continue;

                String objectKey = urlPath.substring(idx);
                byte[] bytes = resource.getInputStream().readAllBytes();

                try (ByteArrayInputStream stream = new ByteArrayInputStream(bytes)) {
                    minioClient.putObject(PutObjectArgs.builder()
                            .bucket(TEMPLATE_BUCKET)
                            .object(objectKey)
                            .stream(stream, bytes.length, -1)
                            .contentType("text/plain")
                            .build());
                }
            }
        } catch (Exception e) {
            log.error("Failed to seed starter template into MinIO", e);
        }
    }

}
