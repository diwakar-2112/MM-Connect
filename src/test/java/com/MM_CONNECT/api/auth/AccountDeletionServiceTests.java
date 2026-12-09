package com.MM_CONNECT.api.auth;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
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
    private final UUID memberId = UUID.randomUUID();
    private final UserRepository users = mock(UserRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FirebaseAuth firebase = mock(FirebaseAuth.class);
    private final FirebaseToken token = mock(FirebaseToken.class);
    private final AccountDeletionService service = new AccountDeletionService(users, jdbc);

    @Test
    void freshMatchingIdentityQueuesCleanupBeforePurgingOnlyThatMember() throws Exception {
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
        member.setFirebaseUid("member-uid");
        member.setRole(role);
        when(users.findByIdForUpdate(memberId)).thenReturn(Optional.of(member));
        when(firebase.verifyIdToken("fresh-token", true)).thenReturn(token);
        when(token.getUid()).thenReturn(uid);
        when(token.getClaims()).thenReturn(Map.of("auth_time", authTime));
    }
}
