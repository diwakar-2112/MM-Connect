package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.auth.otp.EmailOtpService;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.auth.UserRecord;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountDeletionServiceTests {
    private static final String EMAIL = "verified-member@example.test";
    private static final String PHONE = "+12025550123";
    private final UUID memberId = UUID.randomUUID();
    private final UserRepository users = mock(UserRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FirebaseAuth firebase = mock(FirebaseAuth.class);
    private final FirebaseToken token = mock(FirebaseToken.class);
    private final UserRecord linked = mock(UserRecord.class);
    private final EmailOtpService otp = mock(EmailOtpService.class);
    private final AccountDeletionService service = new AccountDeletionService(users, jdbc, Optional.of(otp));

    @Test
    void freshPhoneConfirmationQueuesCleanupBeforePurgingOnlyThatMember() throws Exception {
        allowIdentity("member-uid", "ROLE_USER", Instant.now().getEpochSecond());
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            service.requestDeletion(memberId, "fresh-token");
        }
        var order = inOrder(users, jdbc);
        order.verify(users).findByIdForUpdate(memberId);
        order.verify(jdbc).update(contains("INSERT INTO member_account_deletions"), eq(memberId), eq("member-uid"));
        order.verify(jdbc).update(contains("DELETE FROM admin_audit_events"), eq(memberId), eq(memberId));
        order.verify(jdbc).update("DELETE FROM profile_reviews WHERE user_id = ?", memberId);
        order.verify(jdbc).update("DELETE FROM users WHERE id = ?", memberId);
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void startSendsToVerifiedFirebaseEmailWithoutPurging() throws Exception {
        allowVerifiedEmail();
        var challenge = new EmailOtpService.Challenge(UUID.randomUUID(), 300, 60);
        when(otp.startDeletion(memberId, EMAIL, "198.51.100.12")).thenReturn(challenge);
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            assertEquals(challenge, service.startEmailConfirmation(memberId, "198.51.100.12"));
        }
        verify(otp).startDeletion(memberId, EMAIL, "198.51.100.12");
        verifyNoInteractions(jdbc);
    }

    @Test
    void correctDeletionCodeIsVerifiedBeforePurging() throws Exception {
        allowVerifiedEmail();
        UUID challengeId = UUID.randomUUID();
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            service.verifyEmailAndDelete(memberId, challengeId, "012345");
        }
        var order = inOrder(users, otp, jdbc);
        order.verify(users).findByIdForUpdate(memberId);
        order.verify(otp).verifyDeletion(memberId, EMAIL, challengeId, "012345");
        order.verify(jdbc).update(contains("INSERT INTO member_account_deletions"), eq(memberId), eq("member-uid"));
        order.verify(jdbc).update("DELETE FROM users WHERE id = ?", memberId);
    }

    @Test
    void invalidOrExpiredDeletionCodeDoesNotPurgeOrScheduleCleanup() throws Exception {
        allowVerifiedEmail();
        UUID challengeId = UUID.randomUUID();
        var invalid = mock(EmailOtpService.InvalidCodeException.class);
        doThrow(invalid).when(otp).verifyDeletion(memberId, EMAIL, challengeId, "012345");
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            assertThrows(EmailOtpService.InvalidCodeException.class,
                    () -> service.verifyEmailAndDelete(memberId, challengeId, "012345"));
        }
        verifyNoInteractions(jdbc);
    }

    @Test
    void verifiedEmailMemberCannotBypassOtpUsingFreshPhoneTokenEvenWhenSenderIsDisabled() throws Exception {
        allowVerifiedEmail();
        var disabled = new AccountDeletionService(users, jdbc, Optional.empty());
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            var unavailable = assertThrows(ResponseStatusException.class,
                    () -> disabled.startEmailConfirmation(memberId, "198.51.100.12"));
            assertEquals("DELETION_OTP_UNAVAILABLE", unavailable.getBody().getProperties().get("code"));
            var bypass = assertThrows(ResponseStatusException.class,
                    () -> disabled.requestDeletion(memberId, "fresh-token"));
            assertEquals("EMAIL_OTP_REQUIRED", bypass.getBody().getProperties().get("code"));
        }
        verifyNoInteractions(otp, jdbc);
    }

    @Test
    void accountWithoutVerifiedEmailCannotSendADeletionCodeToAnUnverifiedAddress() throws Exception {
        allowIdentity("member-uid", "ROLE_USER", Instant.now().getEpochSecond());
        when(linked.getEmail()).thenReturn(EMAIL);
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            var error = assertThrows(ResponseStatusException.class,
                    () -> service.startEmailConfirmation(memberId, "198.51.100.12"));
            assertEquals("VERIFIED_EMAIL_REQUIRED", error.getBody().getProperties().get("code"));
        }
        verifyNoInteractions(otp, jdbc);
    }

    @Test
    void renewedTokenWithOldAuthenticationTimeCannotDelete() throws Exception {
        allowIdentity("member-uid", "ROLE_USER", Instant.now().minusSeconds(900).getEpochSecond());
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            var error = assertThrows(ResponseStatusException.class,
                    () -> service.requestDeletion(memberId, "fresh-token"));
            assertEquals("RECENT_SIGN_IN_REQUIRED", error.getBody().getProperties().get("code"));
        }
        verifyNoInteractions(users, jdbc);
    }

    @Test
    void differentFirebaseIdentityOrStaffRoleCannotDelete() throws Exception {
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            allowIdentity("someone-else", "ROLE_USER", Instant.now().getEpochSecond());
            assertThrows(ResponseStatusException.class, () -> service.requestDeletion(memberId, "fresh-token"));
            allowIdentity("member-uid", "ROLE_ADMIN", Instant.now().getEpochSecond());
            assertThrows(ResponseStatusException.class, () -> service.requestDeletion(memberId, "fresh-token"));
        }
        verifyNoInteractions(jdbc);
    }

    @Test
    void invalidOrRevokedFirebaseTokenCannotDelete() throws Exception {
        when(firebase.verifyIdToken("revoked-token", true)).thenThrow(mock(FirebaseAuthException.class));
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            assertThrows(ResponseStatusException.class, () -> service.requestDeletion(memberId, "revoked-token"));
        }
        verifyNoInteractions(users, jdbc);
    }

    private void allowIdentity(String uid, String role, long authTime) throws FirebaseAuthException {
        var member = new User();
        member.setId(memberId);
        member.setFirebaseUid("member-uid");
        member.setRole(role);
        when(users.findByIdForUpdate(memberId)).thenReturn(Optional.of(member));
        when(users.findById(memberId)).thenReturn(Optional.of(member));
        when(firebase.getUser("member-uid")).thenReturn(linked);
        when(linked.getPhoneNumber()).thenReturn(PHONE);
        when(firebase.verifyIdToken("fresh-token", true)).thenReturn(token);
        when(token.getUid()).thenReturn(uid);
        when(token.getClaims()).thenReturn(Map.of("auth_time", authTime, "phone_number", PHONE,
                "firebase", Map.of("sign_in_provider", "phone")));
    }

    private void allowVerifiedEmail() throws FirebaseAuthException {
        allowIdentity("member-uid", "ROLE_USER", Instant.now().getEpochSecond());
        when(linked.isEmailVerified()).thenReturn(true);
        when(linked.getEmail()).thenReturn(EMAIL);
    }
}
