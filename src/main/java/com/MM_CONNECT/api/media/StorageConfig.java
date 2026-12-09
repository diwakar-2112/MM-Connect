package com.MM_CONNECT.api.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

@Configuration
public class StorageConfig {

    @Value("${cloud.storage.endpoint:}")
    private String endpoint;

    @Value("${cloud.storage.region}")
    private String region;

    @Value("${cloud.storage.access-key:}")
    private String accessKey;

    @Value("${cloud.storage.secret-key:}")
    private String secretKey;

    @Value("${cloud.storage.credentials-mode:static}")
    private String credentialsMode;

    @Value("${cloud.storage.path-style-access-enabled:true}")
    private boolean pathStyleAccessEnabled;

    @Bean
    public S3Presigner s3Presigner() {
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(region))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyleAccessEnabled).build())
                .credentialsProvider(credentialsProvider());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    public S3Client s3Client() {
        var builder = S3Client.builder()
                .region(Region.of(region))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyleAccessEnabled).build())
                .credentialsProvider(credentialsProvider())
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(20)));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    private AwsCredentialsProvider credentialsProvider() {
        return switch (credentialsMode) {
            case "static" -> StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
            case "default" -> DefaultCredentialsProvider.create();
            default -> throw new IllegalStateException("Unsupported storage credentials mode");
        };
    }
}
