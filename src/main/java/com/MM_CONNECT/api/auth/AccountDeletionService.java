package com.MM_CONNECT.api.auth;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class AccountDeletionService {
    private static final Duration RECENT_LOGIN = Duration.ofMinutes(5);

    private final UserRepository users;
    private final JdbcTemplate jdbc;

    public AccountDeletionService(UserRepository users, JdbcTemplate jdbc) {
        this.users = users;
        this.jdbc = jdbc;
    }

    @Transactional
    public void requestDeletion(UUID memberId, String firebaseToken) {
        FirebaseToken identity;
        try {
            identity = FirebaseAuth.getInstance().verifyIdToken(firebaseToken, true);
        } catch (FirebaseAuthException ex) {
            var error = new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in again to confirm deletion.");
            error.getBody().setProperty("code", "RECENT_SIGN_IN_REQUIRED");
            throw error;
        }

        Instant now = Instant.now();
        if (!(identity.getClaims().get("auth_time") instanceof Number seconds)
                || seconds.longValue() < now.minus(RECENT_LOGIN).getEpochSecond()
                || seconds.longValue() > now.getEpochSecond()) {
            var error = new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in again to confirm deletion.");
            error.getBody().setProperty("code", "RECENT_SIGN_IN_REQUIRED");
            throw error;
        }

        User member = users.findByIdForUpdate(memberId)
                .filter(user -> "ROLE_USER".equals(user.getRole()) && user.isActive() && user.getDeletedAt() == null)
                .filter(user -> identity.getUid() != null && identity.getUid().equals(user.getFirebaseUid()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Sign in with the account you are deleting."));

        // Previously issued upload URLs last five minutes. Give them time to expire before sweeping storage.
        jdbc.update("""
                INSERT INTO member_account_deletions(user_id, firebase_uid, next_attempt_at)
                VALUES (?, ?, clock_timestamp() + INTERVAL '10 minutes')
                """, memberId, member.getFirebaseUid());
        jdbc.update("""
                DELETE FROM admin_audit_events WHERE target_user_id = ? OR review_id IN
                    (SELECT id FROM profile_reviews WHERE user_id = ?)
                """, memberId, memberId);
        jdbc.update("DELETE FROM profile_reviews WHERE user_id = ?", memberId);
        // The schema cascades from users to profiles, photos, preferences, matches, connections and interactions.
        jdbc.update("DELETE FROM users WHERE id = ?", memberId);
    }
}
