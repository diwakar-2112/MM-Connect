package com.MM_CONNECT.api.auth.otp;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailOtpServiceTests {
    private static final String EMAIL = "member@example.test";
    private static final String CLIENT = "198.51.100.12";
    private static final Instant NOW = Instant.parse("2026-12-09T07:00:00Z");

    private final EmailOtpStore store = mock(EmailOtpStore.class);
    private final EmailOtpIdentity identities = mock(EmailOtpIdentity.class);
    private final EmailOtpService.Mailer mailer = mock(EmailOtpService.Mailer.class);
    private final EmailOtpService service = new EmailOtpService(store, identities, mailer,
            Clock.fixed(NOW, ZoneOffset.UTC), "TEST_ONLY_HMAC_KEY_32_BYTES_MINIMUM_LENGTH");

    @Test
    void reservesBeforeSendingAndIssuesTokenOnlyOnOneSuccessfulConsume() {
        UUID id = service.start(" MEMBER@example.test ", CLIENT).challengeId();
        var order = inOrder(store, mailer);
        var emailKey = ArgumentCaptor.forClass(String.class);
        var clientKey = ArgumentCaptor.forClass(String.class);
        var codeMac = ArgumentCaptor.forClass(String.class);
        var code = ArgumentCaptor.forClass(String.class);
        order.verify(store).reserve(emailKey.capture(), anyString(), clientKey.capture(), eq(id), codeMac.capture(), eq(NOW));
        order.verify(mailer).send(eq(EMAIL), code.capture(), eq(EmailOtpService.Purpose.SIGN_IN));
        assertTrue(code.getValue().matches("[0-9]{6}"));
        assertTrue(emailKey.getValue().matches("[0-9a-f]{64}"));
        assertTrue(clientKey.getValue().matches("[0-9a-f]{64}"));
        assertTrue(codeMac.getValue().matches("[0-9a-f]{64}"));
        verifyNoInteractions(identities);

        when(store.consume(emailKey.getValue(), id, codeMac.getValue(), NOW)).thenReturn(true, false);
        when(identities.issueToken(EMAIL)).thenReturn("test-custom-token");
        assertEquals("test-custom-token", service.verify("Member@Example.Test", id, code.getValue()));
        var reused = assertThrows(ResponseStatusException.class, () -> service.verify(EMAIL, id, code.getValue()));
        assertEquals("INVALID_OR_EXPIRED_OTP", reused.getBody().getProperties().get("code"));
        verify(identities, times(1)).issueToken(EMAIL);
    }

    @Test
    void deletionCodeIsBoundToItsPurposeAccountAndCurrentVerifiedAddress() {
        UUID memberId = UUID.randomUUID();
        UUID id = service.startDeletion(memberId, EMAIL, CLIENT).challengeId();
        var challengeKey = ArgumentCaptor.forClass(String.class);
        var rateLimitKey = ArgumentCaptor.forClass(String.class);
        var codeMac = ArgumentCaptor.forClass(String.class);
        var code = ArgumentCaptor.forClass(String.class);
        verify(store).reserve(challengeKey.capture(), rateLimitKey.capture(), anyString(), eq(id), codeMac.capture(), eq(NOW));
        verify(mailer).send(eq(EMAIL), code.capture(), eq(EmailOtpService.Purpose.ACCOUNT_DELETION));
        assertNotEquals(rateLimitKey.getValue(), challengeKey.getValue());
        when(store.consume(challengeKey.getValue(), id, codeMac.getValue(), NOW)).thenReturn(true, false);

        assertThrows(EmailOtpService.InvalidCodeException.class, () -> service.verify(EMAIL, id, code.getValue()));
        assertThrows(EmailOtpService.InvalidCodeException.class,
                () -> service.verifyDeletion(UUID.randomUUID(), EMAIL, id, code.getValue()));
        assertThrows(EmailOtpService.InvalidCodeException.class,
                () -> service.verifyDeletion(memberId, "updated@example.test", id, code.getValue()));
        service.verifyDeletion(memberId, EMAIL, id, code.getValue());
        assertThrows(EmailOtpService.InvalidCodeException.class,
                () -> service.verifyDeletion(memberId, EMAIL, id, code.getValue()));
        verifyNoInteractions(identities);
    }

    @Test
    void invalidExpiredOrMismatchedChallengeNeverIssuesAnIdentity() {
        var error = assertThrows(ResponseStatusException.class,
                () -> service.verify(EMAIL, UUID.randomUUID(), "123456"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(identities, mailer);
    }

    @Test
    void throttledRequestsDoNotSendEmail() {
        doThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS)).when(store)
                .reserve(anyString(), anyString(), anyString(), any(), anyString(), any());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, assertThrows(ResponseStatusException.class,
                () -> service.start(EMAIL, CLIENT)).getStatusCode());
        verifyNoInteractions(mailer, identities);
    }

    @Test
    void failedEmailInvalidatesOnlyItsOwnChallenge() {
        doThrow(new MailSendException("test mail failure")).when(mailer)
                .send(eq(EMAIL), anyString(), eq(EmailOtpService.Purpose.SIGN_IN));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ResponseStatusException.class,
                () -> service.start(EMAIL, CLIENT)).getStatusCode());
        var reservedEmail = ArgumentCaptor.forClass(String.class);
        var reservedId = ArgumentCaptor.forClass(UUID.class);
        verify(store).reserve(reservedEmail.capture(), anyString(), anyString(), reservedId.capture(), anyString(), eq(NOW));
        verify(store).invalidate(reservedEmail.getValue(), reservedId.getValue());
        verifyNoInteractions(identities);
    }
}
