package com.MM_CONNECT.api.auth.otp;

import com.MM_CONNECT.api.auth.AppAuthService;
import com.MM_CONNECT.api.auth.JwtService;
import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.auth.UserRecord;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailOtpIdentityTests {
    private static final String EMAIL = "member@example.test";
    private static final String UID = "mm-connect-email-otp-test-uid";
    private final UserRepository users = mock(UserRepository.class);
    private final FirebaseAuth firebase = mock(FirebaseAuth.class);
    private final EmailOtpIdentity service = new EmailOtpIdentity(users);

    @Test
    void newOtpAccountAndReturningMemberUseTheSameFirebaseAndBackendIdentity() throws Exception {
        var firebaseUser = firebaseUser(UID);
        var missing = missingIdentity();
        when(firebase.getUserByEmail(EMAIL)).thenThrow(missing).thenReturn(firebaseUser);
        when(firebase.createUser(any(UserRecord.CreateRequest.class))).thenReturn(firebaseUser);
        when(firebase.createCustomToken(UID)).thenReturn("custom-token");
        when(firebase.getUser(UID)).thenReturn(firebaseUser);
        var firebaseId = mock(FirebaseToken.class);
        when(firebaseId.getUid()).thenReturn(UID);
        when(firebaseId.getClaims()).thenReturn(Map.of("email", EMAIL, "email_verified", true));
        when(firebase.verifyIdToken("id-token")).thenReturn(firebaseId);
        when(firebase.verifyIdToken("id-token", true)).thenReturn(firebaseId);

        var profileOwner = new AtomicReference<User>();
        UUID backendId = UUID.randomUUID();
        when(users.findByFirebaseUid(UID)).thenAnswer(call -> Optional.ofNullable(profileOwner.get()));
        when(users.findAllByEmailIgnoreCase(EMAIL)).thenAnswer(call ->
                profileOwner.get() == null ? List.of() : List.of(profileOwner.get()));
        when(users.save(any(User.class))).thenAnswer(call -> {
            User member = call.getArgument(0);
            member.setId(backendId);
            profileOwner.set(member);
            return member;
        });
        var jwt = mock(JwtService.class);
        when(jwt.generateAccessToken(any())).thenAnswer(call -> ((User) call.getArgument(0)).getId().toString());
        var auth = new AppAuthService(users, jwt);

        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            assertEquals("custom-token", service.issueToken(EMAIL));
            var firstSession = auth.processFirebaseLogin("id-token");
            assertTrue(firstSession.isNewUser());
            profileOwner.get().setVerified(true);
            assertEquals("custom-token", service.issueToken(EMAIL));
            var laterSession = auth.processFirebaseLogin("id-token");
            assertFalse(laterSession.isNewUser());
            assertEquals(firstSession.accessToken(), laterSession.accessToken());
            assertTrue(profileOwner.get().isVerified());
        }

        verify(firebase).createUser(any(UserRecord.CreateRequest.class));
        verify(users).save(any(User.class));
    }

    @Test
    void existingGoogleIdentityKeepsItsOwnSignInMethod() throws Exception {
        var google = firebaseUser("google-uid");
        when(firebase.getUserByEmail(EMAIL)).thenReturn(google);
        var error = issueFailure();
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("USE_EXISTING_SIGN_IN", error.getBody().getProperties().get("code"));
        assertEquals("This email is already registered. Please sign in using your original sign-in method.",
                error.getBody().getDetail());
        verify(firebase, never()).createUser(any());
        verify(firebase, never()).createCustomToken(anyString());
    }

    @Test
    void legacyEmailIsReservedEvenWithoutAFirebaseRecord() throws Exception {
        var missing = missingIdentity();
        when(firebase.getUserByEmail(EMAIL)).thenThrow(missing);
        when(users.findAllByEmailIgnoreCase(EMAIL)).thenReturn(List.of(new User(null, "Member@example.test")));
        assertEquals(HttpStatus.CONFLICT, issueFailure().getStatusCode());
        verify(firebase, never()).createUser(any());
    }

    @Test
    void pendingDeletionBlocksIssuingAFirebaseToken() throws Exception {
        var member = firebaseUser(UID);
        when(firebase.getUserByEmail(EMAIL)).thenReturn(member);
        when(users.existsPendingDeletion(UID)).thenReturn(true);
        var error = issueFailure();
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertEquals("ACCOUNT_DELETION_PENDING", error.getBody().getProperties().get("code"));
        verify(firebase, never()).createCustomToken(anyString());
    }

    @Test
    void verifiedClaimCannotRestoreADeletedOtpIdentityIfFirebaseRecordHasNoVerifiedEmail() throws Exception {
        var oldToken = mock(FirebaseToken.class);
        when(oldToken.getUid()).thenReturn(UID);
        when(oldToken.getClaims()).thenReturn(Map.of("email", EMAIL, "email_verified", true));
        when(firebase.verifyIdToken("old-token")).thenReturn(oldToken);
        var bareRecord = mock(UserRecord.class);
        when(firebase.getUser(UID)).thenReturn(bareRecord);
        var jwt = mock(JwtService.class);
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                    () -> new AppAuthService(users, jwt).processFirebaseLogin("old-token")).getStatusCode());
        }
        verifyNoInteractions(users, jwt);
    }

    private ResponseStatusException issueFailure() {
        try (var firebaseStatic = mockStatic(FirebaseAuth.class)) {
            firebaseStatic.when(FirebaseAuth::getInstance).thenReturn(firebase);
            return assertThrows(ResponseStatusException.class, () -> service.issueToken(EMAIL));
        }
    }

    private UserRecord firebaseUser(String uid) {
        var record = mock(UserRecord.class);
        when(record.getUid()).thenReturn(uid);
        when(record.getEmail()).thenReturn(EMAIL);
        when(record.isEmailVerified()).thenReturn(true);
        return record;
    }

    private FirebaseAuthException missingIdentity() {
        var missing = mock(FirebaseAuthException.class);
        when(missing.getAuthErrorCode()).thenReturn(AuthErrorCode.USER_NOT_FOUND);
        return missing;
    }
}
