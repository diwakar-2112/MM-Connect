package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.media.ProfilePhotoCleanup;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountDeletionCleanupTests {
    private final UUID memberId = UUID.randomUUID();
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ProfilePhotoCleanup photos = mock(ProfilePhotoCleanup.class);
    private final FirebaseAuth firebase = mock(FirebaseAuth.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final AccountDeletionCleanup cleanup = new AccountDeletionCleanup(jdbc, photos, transactions);

    @BeforeEach
    void queueOneDueRequest() {
        when(transactions.getTransaction(any(TransactionDefinition.class))).thenAnswer(call -> new SimpleTransactionStatus());
        var deletion = new AccountDeletionCleanup.Deletion(memberId, "member-uid");
        when(jdbc.query(contains("FOR UPDATE SKIP LOCKED"),
                org.mockito.ArgumentMatchers.<RowMapper<AccountDeletionCleanup.Deletion>>any()))
                .thenReturn(List.of(deletion)).thenReturn(List.of());
    }

    @Test
    void cleanupClearsJobEvenIfFirebaseUserWasAlreadyDeleted() throws Exception {
        var missing = mock(FirebaseAuthException.class);
        when(missing.getAuthErrorCode()).thenReturn(AuthErrorCode.USER_NOT_FOUND);
        doThrow(missing).when(firebase).deleteUser("member-uid");
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            cleanup.processDueRequests();
        }
        var order = inOrder(photos, firebase, jdbc);
        order.verify(photos).deletePhotos(memberId);
        order.verify(firebase).deleteUser("member-uid");
        order.verify(jdbc).update("DELETE FROM member_account_deletions WHERE user_id = ?", memberId);
    }

    @Test
    void storageFailureKeepsJobForRetry() {
        doThrow(SdkClientException.create("Test storage failure")).when(photos).deletePhotos(memberId);
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            cleanup.processDueRequests();
        }
        verify(jdbc).update(contains("SET next_attempt_at"), eq(memberId));
        verify(jdbc, never()).update("DELETE FROM member_account_deletions WHERE user_id = ?", memberId);
        verifyNoInteractions(firebase);
    }

    @Test
    void firebaseFailureAlsoKeepsJobForRetry() throws Exception {
        doThrow(mock(FirebaseAuthException.class)).when(firebase).deleteUser("member-uid");
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            cleanup.processDueRequests();
        }
        verify(photos).deletePhotos(memberId);
        verify(jdbc).update(contains("SET next_attempt_at"), eq(memberId));
        verify(jdbc, never()).update("DELETE FROM member_account_deletions WHERE user_id = ?", memberId);
    }
}
