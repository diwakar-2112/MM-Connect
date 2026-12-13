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
        deleteVersions("profiles/" + userId + "/", null);
    }

    void deletePhoto(String key) {
        s3.deleteObject(delete -> delete.bucket(bucket).key(key));
        // The storage policy grants version listing for folder prefixes ending in a slash.
        deleteVersions(key.substring(0, key.lastIndexOf('/') + 1), key);
    }

    private void deleteVersions(String prefix, String exactKey) {
        var request = ListObjectVersionsRequest.builder()
                .bucket(bucket).prefix(prefix).build();
        for (var page : s3.listObjectVersionsPaginator(request)) {
            var objects = new ArrayList<ObjectIdentifier>();
            page.versions().stream().filter(version -> exactKey == null || exactKey.equals(version.key()))
                    .forEach(version -> objects.add(ObjectIdentifier.builder()
                    .key(version.key()).versionId(version.versionId()).build()));
            page.deleteMarkers().stream().filter(marker -> exactKey == null || exactKey.equals(marker.key()))
                    .forEach(marker -> objects.add(ObjectIdentifier.builder()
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
