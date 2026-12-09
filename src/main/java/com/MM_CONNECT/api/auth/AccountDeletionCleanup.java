package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.media.ProfilePhotoCleanup;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.List;
import java.util.UUID;

@Component
public class AccountDeletionCleanup {
    private static final Logger log = LoggerFactory.getLogger(AccountDeletionCleanup.class);

    private final JdbcTemplate jdbc;
    private final ProfilePhotoCleanup photos;
    private final TransactionTemplate transactions;

    public AccountDeletionCleanup(JdbcTemplate jdbc, ProfilePhotoCleanup photos,
                                  PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.photos = photos;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void processDueRequests() {
        for (int processed = 0; processed < 10; processed++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> processNext()))) {
                return;
            }
        }
    }

    private boolean processNext() {
        List<Deletion> due = jdbc.query("""
                SELECT user_id, firebase_uid FROM member_account_deletions
                WHERE next_attempt_at <= now() ORDER BY next_attempt_at, user_id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, index) -> new Deletion(row.getObject("user_id", UUID.class), row.getString("firebase_uid")));
        if (due.isEmpty()) {
            return false;
        }
        Deletion deletion = due.get(0);
        try {
            photos.deletePhotos(deletion.userId());
            deleteFirebaseUser(deletion.firebaseUid());
            jdbc.update("DELETE FROM member_account_deletions WHERE user_id = ?", deletion.userId());
        } catch (SdkException | FirebaseAuthException ex) {
            log.warn("Member account cleanup will retry after an external service failure ({})",
                    ex.getClass().getSimpleName());
            jdbc.update("""
                    UPDATE member_account_deletions SET next_attempt_at = clock_timestamp() + INTERVAL '5 minutes'
                    WHERE user_id = ?
                    """, deletion.userId());
        }
        return true;
    }

    private void deleteFirebaseUser(String uid) throws FirebaseAuthException {
        try {
            FirebaseAuth.getInstance().deleteUser(uid);
        } catch (FirebaseAuthException ex) {
            if (ex.getAuthErrorCode() != AuthErrorCode.USER_NOT_FOUND) {
                throw ex;
            }
        }
    }

    record Deletion(UUID userId, String firebaseUid) {}
}
