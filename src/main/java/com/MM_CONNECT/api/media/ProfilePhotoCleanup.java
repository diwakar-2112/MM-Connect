package com.MM_CONNECT.api.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectVersionsRequest;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;

import java.util.ArrayList;
import java.util.UUID;

@Service
public class ProfilePhotoCleanup {
    private final S3Client s3;
    private final String bucket;

    public ProfilePhotoCleanup(S3Client s3, @Value("${cloud.storage.bucket}") String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    public void deletePhotos(UUID userId) {
        var request = ListObjectVersionsRequest.builder()
                .bucket(bucket).prefix("profiles/" + userId + "/").build();
        for (var page : s3.listObjectVersionsPaginator(request)) {
            var objects = new ArrayList<ObjectIdentifier>();
            page.versions().forEach(version -> objects.add(ObjectIdentifier.builder()
                    .key(version.key()).versionId(version.versionId()).build()));
            page.deleteMarkers().forEach(marker -> objects.add(ObjectIdentifier.builder()
                    .key(marker.key()).versionId(marker.versionId()).build()));
            if (!objects.isEmpty()) {
                var result = s3.deleteObjects(delete -> delete.bucket(bucket)
                        .delete(payload -> payload.objects(objects).quiet(true)));
                if (!result.errors().isEmpty()) {
                    throw SdkClientException.create("S3 could not delete every requested photo version");
                }
            }
        }
    }
}
