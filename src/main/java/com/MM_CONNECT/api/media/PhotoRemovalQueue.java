package com.MM_CONNECT.api.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.exception.SdkException;

@Component
public class PhotoRemovalQueue {
    private static final Logger log = LoggerFactory.getLogger(PhotoRemovalQueue.class);

    private final JdbcTemplate jdbc;
    private final ProfilePhotoCleanup cleanup;
    private final TransactionTemplate transactions;

    public PhotoRemovalQueue(JdbcTemplate jdbc, ProfilePhotoCleanup cleanup, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.cleanup = cleanup;
        this.transactions = new TransactionTemplate(manager);
    }

    void enqueue(String key) {
        // Wait out any previously issued upload link before removing the object's versions.
        jdbc.update("""
                INSERT INTO removed_profile_photo_objects(storage_key, next_attempt_at)
                VALUES (?, clock_timestamp() + INTERVAL '5 minutes 5 seconds')
                ON CONFLICT (storage_key) DO NOTHING
                """, key);
    }

    boolean wasRemoved(String key) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM removed_profile_photo_objects WHERE storage_key = ?)
                """, Boolean.class, key));
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void processDuePhotos() {
        for (int processed = 0; processed < 10; processed++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> processNext()))) return;
        }
    }

    private boolean processNext() {
        var due = jdbc.queryForList("""
                SELECT storage_key FROM removed_profile_photo_objects
                WHERE next_attempt_at <= now() ORDER BY next_attempt_at, storage_key
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """, String.class);
        if (due.isEmpty()) return false;
        String key = due.get(0);
        try {
            cleanup.deletePhoto(key);
            // Keep the record so a client cannot reconfirm a deleted upload.
            jdbc.update("UPDATE removed_profile_photo_objects SET next_attempt_at = NULL WHERE storage_key = ?", key);
        } catch (SdkException ex) {
            log.warn("Profile photo cleanup will retry after a storage failure ({})", ex.getClass().getSimpleName());
            jdbc.update("""
                    UPDATE removed_profile_photo_objects SET next_attempt_at = clock_timestamp() + INTERVAL '5 minutes'
                    WHERE storage_key = ?
                    """, key);
        }
        return true;
    }
}
