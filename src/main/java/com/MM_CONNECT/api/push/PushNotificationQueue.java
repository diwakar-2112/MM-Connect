package com.MM_CONNECT.api.push;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class PushNotificationQueue {
    private final JdbcTemplate jdbc;
    private final boolean enabled;

    public PushNotificationQueue(JdbcTemplate jdbc, @Value("${app.push-notifications.enabled:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(UUID userId, PushEvent event, UUID subjectId) {
        if (!enabled) {
            return;
        }
        // Keep the selected device rows linked until the domain transaction commits.
        jdbc.update("""
                WITH devices AS MATERIALIZED (
                    SELECT id FROM member_push_devices WHERE user_id = ? FOR KEY SHARE
                )
                INSERT INTO member_push_deliveries (device_id, event_type, subject_id)
                SELECT id, ?, ? FROM devices
                ON CONFLICT (device_id, event_type, subject_id) DO NOTHING
                """, userId, event.name(), subjectId);
    }

    Optional<Delivery> nextDue() {
        // Serialize delivery with unlink and account deletion without blocking an enqueue's key-share lock.
        return jdbc.query("""
                SELECT delivery.id, delivery.device_id, delivery.event_type, delivery.subject_id,
                       delivery.attempts, delivery.expires_at, device.user_id, device.installation_id
                FROM member_push_devices device
                JOIN member_push_deliveries delivery ON delivery.device_id = device.id
                JOIN users recipient ON recipient.id = device.user_id
                WHERE delivery.next_attempt_at <= now() AND delivery.expires_at > now()
                  AND recipient.role = 'ROLE_USER' AND recipient.is_active AND recipient.deleted_at IS NULL
                ORDER BY delivery.next_attempt_at, delivery.id
                LIMIT 1 FOR NO KEY UPDATE OF device, delivery SKIP LOCKED
                """, (row, index) -> new Delivery(row.getObject("id", UUID.class),
                row.getObject("device_id", UUID.class), row.getObject("user_id", UUID.class),
                row.getString("installation_id"), PushEvent.valueOf(row.getString("event_type")),
                row.getObject("subject_id", UUID.class), row.getInt("attempts"),
                row.getTimestamp("expires_at").toInstant())).stream().findFirst();
    }

    boolean canSend(Delivery delivery) {
        return switch (delivery.event()) {
            case CONNECTION_REQUEST_RECEIVED -> connectionStillVisible(delivery, "SENT");
            case CONNECTION_REQUEST_ACCEPTED -> connectionStillVisible(delivery, "ACCEPTED");
            case PROFILE_APPROVED, PROFILE_CHANGES_REQUIRED -> true;
        };
    }

    private boolean connectionStillVisible(Delivery delivery, String status) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM connections c
                    JOIN users other ON other.id = CASE WHEN c.sender_id = ? THEN c.receiver_id ELSE c.sender_id END
                    WHERE c.id = ? AND c.status = ?
                      AND (c.sender_id = ? OR c.receiver_id = ?)
                      AND other.role = 'ROLE_USER' AND other.is_active AND other.deleted_at IS NULL
                      AND NOT EXISTS (
                          SELECT 1 FROM user_interactions blocked WHERE blocked.action = 'BLOCKED'
                          AND ((blocked.actor_id = c.sender_id AND blocked.target_id = c.receiver_id)
                            OR (blocked.actor_id = c.receiver_id AND blocked.target_id = c.sender_id))
                      )
                )
                """, Boolean.class, delivery.userId(), delivery.subjectId(), status,
                delivery.userId(), delivery.userId()));
    }

    void complete(UUID deliveryId) {
        jdbc.update("DELETE FROM member_push_deliveries WHERE id = ?", deliveryId);
    }

    void retry(UUID deliveryId, Duration delay) {
        jdbc.update("""
                UPDATE member_push_deliveries
                SET attempts = attempts + 1, next_attempt_at = clock_timestamp() + make_interval(secs => ?)
                WHERE id = ?
                """, Math.min(delay.toSeconds(), Duration.ofDays(1).toSeconds()), deliveryId);
    }

    void removeInvalidDevice(UUID deviceId) {
        jdbc.update("DELETE FROM member_push_devices WHERE id = ?", deviceId);
    }

    void discardExpired() {
        jdbc.update("DELETE FROM member_push_deliveries WHERE expires_at <= now()");
    }

    record Delivery(UUID id, UUID deviceId, UUID userId, String installationId, PushEvent event, UUID subjectId,
                    int attempts, Instant expiresAt) {}
}
