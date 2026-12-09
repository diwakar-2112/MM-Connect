package com.MM_CONNECT.api.auth.otp;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.web.server.ResponseStatusException;

public class EmailOtpService {
    private static final Logger log = LoggerFactory.getLogger(EmailOtpService.class);
    private static final SecureRandom random = new SecureRandom();

    @FunctionalInterface
    interface Mailer {
        void send(String recipient, String code, Purpose purpose);
    }

    enum Purpose {
        SIGN_IN("sign-in"), ACCOUNT_DELETION("account deletion");

        private final String label;

        Purpose(String label) { this.label = label; }

        String label() { return label; }
    }

    public record Challenge(UUID challengeId, int expiresInSeconds, int resendAfterSeconds) {}

    public static class InvalidCodeException extends ResponseStatusException {
        InvalidCodeException() {
            super(HttpStatus.BAD_REQUEST, "The code is invalid or expired.");
            getBody().setProperty("code", "INVALID_OR_EXPIRED_OTP");
        }
    }

    private final EmailOtpStore store;
    private final EmailOtpIdentity identities;
    private final Mailer mailer;
    private final Clock clock;
    private final SecretKeySpec hmacKey;

    EmailOtpService(EmailOtpStore store, EmailOtpIdentity identities, Mailer mailer, Clock clock, String secret) {
        this.store = store;
        this.identities = identities;
        this.mailer = mailer;
        this.clock = clock;
        if (secret == null || secret.isBlank() || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Email OTP requires a private HMAC key of at least 32 bytes");
        }
        this.hmacKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public Challenge start(String email, String clientAddress) {
        String normalized = normalize(email);
        return send(emailKey(normalized), normalized, clientAddress, Purpose.SIGN_IN);
    }

    public Challenge startDeletion(UUID memberId, String verifiedEmail, String clientAddress) {
        String normalized = normalize(verifiedEmail);
        return send(deletionKey(memberId, normalized), normalized, clientAddress, Purpose.ACCOUNT_DELETION);
    }

    private Challenge send(String challengeKey, String recipient, String clientAddress, Purpose purpose) {
        String clientKey = digest("ip:" + clientAddress);
        UUID id = UUID.randomUUID();
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        store.reserve(challengeKey, emailKey(recipient), clientKey, id, codeMac(id, code), clock.instant());
        try {
            mailer.send(recipient, code, purpose);
        } catch (MailException failure) {
            store.invalidate(challengeKey, id);
            log.warn("Email OTP delivery failed ({})", failure.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not send the code. Try again later.");
        }
        return new Challenge(id, EmailOtpStore.VALID_SECONDS, EmailOtpStore.RESEND_SECONDS);
    }

    public String verify(String email, UUID id, String code) {
        String normalized = normalize(email);
        consume(emailKey(normalized), id, code);
        return identities.issueToken(normalized);
    }

    public void verifyDeletion(UUID memberId, String verifiedEmail, UUID id, String code) {
        consume(deletionKey(memberId, normalize(verifiedEmail)), id, code);
    }

    private void consume(String challengeKey, UUID id, String code) {
        if (!store.consume(challengeKey, id, codeMac(id, code), clock.instant())) {
            throw new InvalidCodeException();
        }
    }

    private String emailKey(String normalizedEmail) {
        return digest("email:" + normalizedEmail);
    }

    private String deletionKey(UUID memberId, String normalizedEmail) {
        return digest("delete:" + memberId + ":" + normalizedEmail);
    }

    private String codeMac(UUID id, String code) {
        return digest("code:" + id + ":" + code);
    }

    private String digest(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Could not calculate the email OTP digest", failure);
        }
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
