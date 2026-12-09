package com.MM_CONNECT.api.auth.otp;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class EmailOtpIdentity {
    private static final Logger log = LoggerFactory.getLogger(EmailOtpIdentity.class);
    // Admin-assigned UID namespace for identities provisioned by this email-only sign-in method.
    private static final String UID_PREFIX = "mm-connect-email-otp-";

    private final UserRepository users;

    EmailOtpIdentity(UserRepository users) {
        this.users = users;
    }

    public static boolean ownsUid(String uid) {
        return uid != null && uid.startsWith(UID_PREFIX);
    }

    String issueToken(String email) {
        FirebaseAuth firebase = FirebaseAuth.getInstance();
        try {
            UserRecord identity = lookup(firebase, email);
            if (identity == null) {
                if (!users.findAllByEmailIgnoreCase(email).isEmpty()) {
                    throw useExistingSignIn();
                }
                identity = provision(firebase, email);
            }
            String uid = identity.getUid();
            if (users.existsPendingDeletion(uid)) {
                var error = new ResponseStatusException(HttpStatus.FORBIDDEN, "Account deletion is in progress.");
                error.getBody().setProperty("code", "ACCOUNT_DELETION_PENDING");
                throw error;
            }
            if (!ownsUid(uid) || !identity.isEmailVerified() || identity.isDisabled()
                    || !email.equalsIgnoreCase(identity.getEmail())) {
                throw useExistingSignIn();
            }
            for (User member : users.findAllByEmailIgnoreCase(email)) {
                if (!uid.equals(member.getFirebaseUid()) || !"ROLE_USER".equals(member.getRole())
                        || !member.isActive() || member.getDeletedAt() != null) {
                    throw useExistingSignIn();
                }
            }
            return firebase.createCustomToken(uid);
        } catch (FirebaseAuthException failure) {
            log.warn("Firebase email OTP sign-in failed ({})", failure.getAuthErrorCode());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not complete sign-in. Request a new code and try again.");
        }
    }

    private UserRecord lookup(FirebaseAuth firebase, String email) throws FirebaseAuthException {
        try {
            return firebase.getUserByEmail(email);
        } catch (FirebaseAuthException failure) {
            if (failure.getAuthErrorCode() == AuthErrorCode.USER_NOT_FOUND) {
                return null;
            }
            throw failure;
        }
    }

    private UserRecord provision(FirebaseAuth firebase, String email) throws FirebaseAuthException {
        try {
            return firebase.createUser(new UserRecord.CreateRequest().setUid(UID_PREFIX + UUID.randomUUID())
                    .setEmail(email).setEmailVerified(true));
        } catch (FirebaseAuthException failure) {
            if (failure.getAuthErrorCode() == AuthErrorCode.EMAIL_ALREADY_EXISTS) {
                return firebase.getUserByEmail(email);
            }
            throw failure;
        }
    }

    private ResponseStatusException useExistingSignIn() {
        var error = new ResponseStatusException(HttpStatus.CONFLICT,
                "This email is already registered. Please sign in using your original sign-in method.");
        error.getBody().setProperty("code", "USE_EXISTING_SIGN_IN");
        return error;
    }
}
