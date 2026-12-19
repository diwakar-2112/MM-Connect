package com.MM_CONNECT.api.push;

import com.MM_CONNECT.api.auth.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class PushDeviceService {
    private final JdbcTemplate jdbc;
    private final UserRepository users;

    public PushDeviceService(JdbcTemplate jdbc, UserRepository users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    @Transactional
    public UUID register(UUID userId, String installationId) {
        users.findByIdForUpdate(userId)
                .filter(user -> "ROLE_USER".equals(user.getRole()) && user.isActive() && user.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is unavailable."));

        // A conflicting registration is safe to retry for the same member only.
        return jdbc.query("""
                INSERT INTO member_push_devices (user_id, installation_id) VALUES (?, ?)
                ON CONFLICT (installation_id) DO UPDATE SET installation_id = EXCLUDED.installation_id
                WHERE member_push_devices.user_id = EXCLUDED.user_id
                RETURNING id
                """, (row, index) -> row.getObject("id", UUID.class), userId, installationId).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "This installation is already linked. Unlink it before registering again."));
    }

    public void unregister(UUID userId, UUID deviceId) {
        jdbc.update("DELETE FROM member_push_devices WHERE id = ? AND user_id = ?", deviceId, userId);
    }
}
