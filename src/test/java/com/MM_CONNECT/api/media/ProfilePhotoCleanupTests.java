package com.MM_CONNECT.api.media;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.paginators.ListObjectVersionsIterable;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfilePhotoCleanupTests {
    private final S3Client storage = mock(S3Client.class);
    private final UUID memberId = UUID.randomUUID();
    private final ProfilePhotoCleanup cleanup = new ProfilePhotoCleanup(storage, "photo-test-bucket");
    private final ListObjectVersionsRequest request = ListObjectVersionsRequest.builder()
            .bucket("photo-test-bucket").prefix("profiles/" + memberId + "/").build();
    private final String unconfirmedKey = request.prefix() + "unconfirmed.jpg";

    @Test
    void purgesEveryVersionAndMarkerUnderExactMemberPrefix() {
        givePages(ListObjectVersionsResponse.builder()
                .versions(ObjectVersion.builder().key(unconfirmedKey).versionId("v1").build()).build(),
                ListObjectVersionsResponse.builder()
                        .deleteMarkers(DeleteMarkerEntry.builder().key(unconfirmedKey).versionId("marker").build())
                        .versions(ObjectVersion.builder().key(request.prefix() + "photo.jpg").versionId("null").build())
                        .build());
        var sent = new java.util.ArrayList<DeleteObjectsRequest>();
        when(storage.deleteObjects(org.mockito.ArgumentMatchers.<Consumer<DeleteObjectsRequest.Builder>>any()))
                .thenAnswer(call -> {
                    var builder = DeleteObjectsRequest.builder();
                    call.<Consumer<DeleteObjectsRequest.Builder>>getArgument(0).accept(builder);
                    sent.add(builder.build());
                    return DeleteObjectsResponse.builder().build();
                });

        cleanup.deletePhotos(memberId);

        assertEquals(2, sent.size());
        assertTrue(sent.stream().allMatch(delete -> request.bucket().equals(delete.bucket())));
        assertEquals(List.of("v1", "null", "marker"), sent.stream()
                .flatMap(delete -> delete.delete().objects().stream()).map(ObjectIdentifier::versionId).toList());
        verify(storage).listObjectVersionsPaginator(request);
    }

    @Test
    void itemErrorsInSuccessfulS3ResponseStillFailCleanup() {
        givePages(ListObjectVersionsResponse.builder()
                .versions(ObjectVersion.builder().key(unconfirmedKey).versionId("v1").build()).build());
        when(storage.deleteObjects(org.mockito.ArgumentMatchers.<Consumer<DeleteObjectsRequest.Builder>>any()))
                .thenReturn(DeleteObjectsResponse.builder().errors(S3Error.builder().code("AccessDenied").build()).build());
        assertThrows(SdkClientException.class, () -> cleanup.deletePhotos(memberId));
    }

    private void givePages(ListObjectVersionsResponse... responses) {
        var pages = mock(ListObjectVersionsIterable.class);
        when(pages.iterator()).thenReturn(List.of(responses).iterator());
        when(storage.listObjectVersionsPaginator(request)).thenReturn(pages);
    }
}
