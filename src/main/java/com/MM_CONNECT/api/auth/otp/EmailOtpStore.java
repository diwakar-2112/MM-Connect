package com.MM_CONNECT.api.auth.otp;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public class EmailOtpStore {
    static final int VALID_SECONDS = 300;
    static final int RESEND_SECONDS = 60;
    private static final int MAX_ATTEMPTS = 5;

    private final JdbcTemplate jdbc;
    private final int dailySendLimit;

    public EmailOtpStore(JdbcTemplate jdbc, int dailySendLimit) {
        this.jdbc = jdbc;
        if (dailySendLimit < 1) {
            throw new IllegalArgumentException("The email OTP daily send limit must be positive");
        }
        this.dailySendLimit = dailySendLimit;
    }

    @Transactional
    public void reserve(String challengeKey, String emailKey, String clientKey, UUID id, String codeMac, Instant now) {
        int inserted = jdbc.update("""
                INSERT INTO member_email_otp_challenges
                    (email_key, challenge_id, code_mac, issued_at, expires_at, attempts_left)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (email_key) DO UPDATE SET challenge_id = EXCLUDED.challenge_id,
                    code_mac = EXCLUDED.code_mac, issued_at = EXCLUDED.issued_at,
                    expires_at = EXCLUDED.expires_at, attempts_left = EXCLUDED.attempts_left
                WHERE member_email_otp_challenges.issued_at <= ?
                """, challengeKey, id, codeMac, now.atOffset(ZoneOffset.UTC),
                now.plusSeconds(VALID_SECONDS).atOffset(ZoneOffset.UTC), MAX_ATTEMPTS,
                now.minusSeconds(RESEND_SECONDS).atOffset(ZoneOffset.UTC));
        if (inserted == 0) {
            throw limited("Please wait before requesting another code.");
        }

        var hour = now.truncatedTo(ChronoUnit.HOURS);
        increment("email:" + emailKey, hour, 5);
        increment("ip:" + clientKey, hour, 30);
        increment("global", now.truncatedTo(ChronoUnit.DAYS), dailySendLimit);
    }

    public boolean consume(String challengeKey, UUID id, String codeMac, Instant now) {
        // Every attempt is one atomic update. A match consumes the challenge, even under parallel requests.
        return jdbc.query("""
                UPDATE member_email_otp_challenges
                SET attempts_left = CASE WHEN code_mac = ? THEN 0 ELSE attempts_left - 1 END
                WHERE email_key = ? AND challenge_id = ? AND expires_at > ? AND attempts_left > 0
                RETURNING code_mac = ? AS matched
                """, (row, index) -> row.getBoolean("matched"), codeMac, challengeKey, id,
                now.atOffset(ZoneOffset.UTC), codeMac).contains(true);
    }

    public void invalidate(String challengeKey, UUID id) {
        jdbc.update("""
                UPDATE member_email_otp_challenges SET attempts_left = 0 WHERE email_key = ? AND challenge_id = ?
                """, challengeKey, id);
    }

    @Scheduled(initialDelay = 3_600_000, fixedDelay = 3_600_000)
    public void removeExpiredRecords() {
        jdbc.update("DELETE FROM member_email_otp_challenges WHERE expires_at <= now()");
        jdbc.update("DELETE FROM member_email_otp_send_limits WHERE window_start < now() - INTERVAL '2 days'");
    }

    private void increment(String bucket, Instant window, int limit) {
        int reserved = jdbc.update("""
                INSERT INTO member_email_otp_send_limits(bucket, window_start, sent_count) VALUES (?, ?, 1)
                ON CONFLICT (bucket, window_start) DO UPDATE
                    SET sent_count = member_email_otp_send_limits.sent_count + 1
                WHERE member_email_otp_send_limits.sent_count < ?
                """, bucket, window.atOffset(ZoneOffset.UTC), limit);
        if (reserved == 0) {
            throw limited("Too many code requests. Try again later.");
        }
    }

    private ResponseStatusException limited(String detail) {
        var error = new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, detail);
        error.getBody().setProperty("code", "OTP_RATE_LIMITED");
        return error;
    }
}
