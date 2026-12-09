package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.auth.otp.EmailOtpService;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.auth.UserRecord;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class AccountDeletionService {
    private static final Duration RECENT_LOGIN = Duration.ofMinutes(5);

    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final Optional<EmailOtpService> emailOtp;

    public AccountDeletionService(UserRepository users, JdbcTemplate jdbc, Optional<EmailOtpService> emailOtp) {
        this.users = users;
        this.jdbc = jdbc;
        this.emailOtp = emailOtp;
    }

    public EmailOtpService.Challenge startEmailConfirmation(UUID memberId, String clientAddress) {
        User member = requireMember(users.findById(memberId));
        return requireEmailOtp().startDeletion(memberId, verifiedEmail(member), clientAddress);
    }

    @Transactional(noRollbackFor = EmailOtpService.InvalidCodeException.class)
    public void verifyEmailAndDelete(UUID memberId, UUID challengeId, String code) {
        User member = requireMember(users.findByIdForUpdate(memberId));
        requireEmailOtp().verifyDeletion(memberId, verifiedEmail(member), challengeId, code);
        deleteMember(member);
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

        User member = requireMember(users.findByIdForUpdate(memberId));
        if (!member.getFirebaseUid().equals(identity.getUid())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in with the account you are deleting.");
        }
        UserRecord linked = firebaseUser(member);
        if (hasVerifiedEmail(linked)) {
            throw failure(HttpStatus.FORBIDDEN, "EMAIL_OTP_REQUIRED", "Confirm deletion with the code sent to your verified email.");
        }
        if (!(identity.getClaims().get("firebase") instanceof Map<?, ?> metadata)
                || !"phone".equals(metadata.get("sign_in_provider"))
                || linked.getPhoneNumber() == null || linked.getPhoneNumber().isBlank()
                || !linked.getPhoneNumber().equals(identity.getClaims().get("phone_number"))) {
            throw failure(HttpStatus.FORBIDDEN, "RECENT_PHONE_SIGN_IN_REQUIRED",
                    "Sign in again with your registered phone number to confirm deletion.");
        }
        deleteMember(member);
    }

    private User requireMember(Optional<User> candidate) {
        return candidate.filter(user -> "ROLE_USER".equals(user.getRole()) && user.isActive()
                        && user.getDeletedAt() == null && user.getFirebaseUid() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in with the account you are deleting."));
    }

    private String verifiedEmail(User member) {
        UserRecord linked = firebaseUser(member);
        if (!hasVerifiedEmail(linked)) {
            throw failure(HttpStatus.FORBIDDEN, "VERIFIED_EMAIL_REQUIRED", "This account needs a verified email to confirm deletion by email.");
        }
        return linked.getEmail();
    }

    private UserRecord firebaseUser(User member) {
        UserRecord linked;
        try {
            linked = FirebaseAuth.getInstance().getUser(member.getFirebaseUid());
        } catch (FirebaseAuthException ex) {
            if (ex.getAuthErrorCode() == AuthErrorCode.USER_NOT_FOUND) {
                throw failure(HttpStatus.FORBIDDEN, "ACCOUNT_UNAVAILABLE", "The linked sign-in account is unavailable.");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not check your sign-in account. Try again later.");
        }
        if (linked.isDisabled()) {
            throw failure(HttpStatus.FORBIDDEN, "ACCOUNT_UNAVAILABLE", "The linked sign-in account is unavailable.");
        }
        return linked;
    }

    private boolean hasVerifiedEmail(UserRecord linked) {
        return linked.isEmailVerified() && linked.getEmail() != null && !linked.getEmail().isBlank();
    }

    private EmailOtpService requireEmailOtp() {
        return emailOtp.orElseThrow(() -> failure(HttpStatus.SERVICE_UNAVAILABLE, "DELETION_OTP_UNAVAILABLE",
                "Email confirmation is temporarily unavailable. Try again later."));
    }

    private ResponseStatusException failure(HttpStatus status, String code, String detail) {
        var error = new ResponseStatusException(status, detail);
        error.getBody().setProperty("code", code);
        return error;
    }

    private void deleteMember(User member) {
        UUID memberId = member.getId();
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
