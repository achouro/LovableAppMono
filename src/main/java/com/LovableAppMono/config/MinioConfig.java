package com.LovableAppMono.config;

//import lombok.Value;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.errors.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;

@Configuration
public class MinioConfig {
    @Value("${minio.url}")
    private String minioUrl;

    @Value("${minio.access-key}")
    private String accessKey;

    @Value("${minio.secret-key}")
    private String secretKey;

    @Value("${minio.project-bucket}")
    private String projectBucket;

    @Bean
    public MinioClient minioClient() throws ServerException, InsufficientDataException, ErrorResponseException, IOException, NoSuchAlgorithmException, InvalidKeyException, InvalidResponseException, XmlParserException, InternalException {
        MinioClient client=MinioClient.builder()
                .endpoint(minioUrl)
                .credentials(accessKey, secretKey)
                .build();

        boolean exists= client.bucketExists(BucketExistsArgs.builder().bucket(projectBucket).build());

        if(!exists){
            client.makeBucket(MakeBucketArgs.builder().bucket(projectBucket).build());
        }

        return  client;
    }
    //-v ~/minio-data:/data \
    //  pgsty/silo:latest silo server /data --console-address ":9001"

}
