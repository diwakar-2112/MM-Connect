package com.MM_CONNECT.api.media;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.util.List;

import static org.mockito.Mockito.*;

class PhotoRemovalQueueTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ProfilePhotoCleanup cleanup = mock(ProfilePhotoCleanup.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final PhotoRemovalQueue queue = new PhotoRemovalQueue(jdbc, cleanup, transactions);
    private final String key = "profiles/test/photo.jpg";

    @BeforeEach
    void oneDuePhoto() {
        when(transactions.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(call -> new SimpleTransactionStatus());
        when(jdbc.queryForList(contains("FOR UPDATE SKIP LOCKED"), eq(String.class)))
                .thenReturn(List.of(key)).thenReturn(List.of());
    }

    @Test
    void completedCleanupRetainsTheUploadRevocation() {
        queue.processDuePhotos();
        verify(cleanup).deletePhoto(key);
        verify(jdbc).update("UPDATE removed_profile_photo_objects SET next_attempt_at = NULL WHERE storage_key = ?", key);
    }

    @Test
    void storageFailureSchedulesAnotherAttempt() {
        doThrow(SdkClientException.create("Fixture failure")).when(cleanup).deletePhoto(key);
        queue.processDuePhotos();
        verify(jdbc).update(contains("INTERVAL '5 minutes'"), eq(key));
        verify(jdbc, never()).update(contains("next_attempt_at = NULL"), eq(key));
    }
}
