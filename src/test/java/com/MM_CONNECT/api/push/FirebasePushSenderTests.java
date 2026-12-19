package com.MM_CONNECT.api.push;

import com.google.api.client.json.gson.GsonFactory;
import com.google.api.core.ApiFutures;
import com.google.firebase.ErrorCode;
import com.google.firebase.IncomingHttpResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirebasePushSenderTests {
    private final Instant now = Instant.parse("2026-12-19T00:00:00Z");
    private final FirebaseMessaging messaging = mock(FirebaseMessaging.class);
    private final FirebasePushSender sender = new FirebasePushSender(messaging, "com.milan.matrimony",
            Clock.fixed(now, ZoneOffset.UTC));
    private final String installationId = "c012345678901234567890";
    private final String eventId = UUID.randomUUID().toString();
    private final PushSender.Message payload = new PushSender.Message("Apna Rishta", "You have a new connection request.",
            Map.of("type", "CONNECTION_REQUEST_RECEIVED", "eventId", eventId, "requestId", UUID.randomUUID().toString()));

    @Test
    void sendsTheRegisteredFidWithAndroidPackageTtlAndRoutingData() throws Exception {
        when(messaging.sendAsync(any(Message.class))).thenReturn(ApiFutures.immediateFuture("test-message"));

        assertEquals(PushSender.Outcome.ACCEPTED, send().outcome());

        var request = ArgumentCaptor.forClass(Message.class);
        verify(messaging).sendAsync(request.capture());
        var json = new JsonMapper().readTree(GsonFactory.getDefaultInstance().toString(request.getValue()));
        assertEquals(installationId, json.path("fid").asString());
        assertFalse(json.has("token"));
        assertEquals("com.milan.matrimony", json.at("/android/restricted_package_name").asString());
        assertEquals("92s", json.at("/android/ttl").asString());
        assertEquals(eventId, json.at("/android/notification/tag").asString());
        assertEquals(payload.body(), json.at("/notification/body").asString());
        assertEquals(payload.data().get("requestId"), json.at("/data/requestId").asString());
        assertEquals(eventId, json.at("/data/eventId").asString());
    }

    @Test
    void removesOnlyAnInstallationReportedUnregisteredByFcm() {
        failWith(ErrorCode.NOT_FOUND, MessagingErrorCode.UNREGISTERED, null);
        assertEquals(PushSender.Outcome.INVALID_INSTALLATION, send().outcome());

        failWith(ErrorCode.INVALID_ARGUMENT, MessagingErrorCode.INVALID_ARGUMENT, null);
        assertEquals(PushSender.Outcome.REJECTED, send().outcome());

        failWith(ErrorCode.PERMISSION_DENIED, MessagingErrorCode.SENDER_ID_MISMATCH, null);
        assertEquals(PushSender.Outcome.REJECTED, send().outcome());
    }

    @Test
    void honorsRetryAfterFromTransientFcmResponses() {
        var response = mock(IncomingHttpResponse.class);
        when(response.getHeaders()).thenReturn(Map.of("retry-after", List.of("120")));
        failWith(ErrorCode.RESOURCE_EXHAUSTED, MessagingErrorCode.QUOTA_EXCEEDED, response);
        assertEquals(new PushSender.Result(PushSender.Outcome.RETRY, Duration.ofMinutes(2)), send());

        when(response.getHeaders()).thenReturn(Map.of("Retry-After", "Sat, 19 Dec 2026 00:03:00 GMT"));
        failWith(ErrorCode.UNAVAILABLE, MessagingErrorCode.UNAVAILABLE, response);
        assertEquals(new PushSender.Result(PushSender.Outcome.RETRY, Duration.ofMinutes(3)), send());
    }

    @Test
    void cancelsTheSdkCallWhenItExceedsTheWorkerDeadline() throws Exception {
        var pending = com.google.api.core.SettableApiFuture.<String>create();
        var future = spy(pending);
        doThrow(new TimeoutException()).when(future).get(5, TimeUnit.SECONDS);
        when(messaging.sendAsync(any(Message.class))).thenReturn(future);
        assertEquals(PushSender.Outcome.RETRY, send().outcome());
        assertTrue(future.isCancelled());
    }

    @Test
    void expiredDeliveryDoesNotReachFcm() {
        assertEquals(PushSender.Outcome.REJECTED, sender.send(installationId, payload, now).outcome());
        verifyNoInteractions(messaging);
    }

    private PushSender.Result send() {
        return sender.send(installationId, payload, now.plusSeconds(92));
    }

    private void failWith(ErrorCode code, MessagingErrorCode messagingCode, IncomingHttpResponse response) {
        var failure = mock(FirebaseMessagingException.class);
        when(failure.getErrorCode()).thenReturn(code);
        when(failure.getMessagingErrorCode()).thenReturn(messagingCode);
        when(failure.getHttpResponse()).thenReturn(response);
        when(messaging.sendAsync(any(Message.class))).thenReturn(ApiFutures.immediateFailedFuture(failure));
    }
}
