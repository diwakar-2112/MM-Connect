package com.MM_CONNECT.api.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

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
                .serviceConfiguration(software.amazon.awssdk.services.s3.S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyleAccessEnabled)
                        .build());
        if ("static".equals(credentialsMode)) {
            builder.credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKey, secretKey)));
        } else if ("default".equals(credentialsMode)) {
            // Environment credentials on Lightsail; role credentials on supported hosts.
            builder.credentialsProvider(DefaultCredentialsProvider.create());
        } else {
            throw new IllegalStateException("Unsupported storage credentials mode");
        }
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }
}
