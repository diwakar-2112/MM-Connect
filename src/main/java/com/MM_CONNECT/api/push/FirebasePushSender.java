package com.MM_CONNECT.api.push;

import com.google.firebase.IncomingHttpResponse;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class FirebasePushSender implements PushSender {
    private static final Logger log = LoggerFactory.getLogger(FirebasePushSender.class);
    private static final long SEND_TIMEOUT_SECONDS = 5;

    private final FirebaseMessaging messaging;
    private final String androidPackageName;
    private final Clock clock;

    FirebasePushSender(FirebaseMessaging messaging, String androidPackageName, Clock clock) {
        this.messaging = messaging;
        this.androidPackageName = androidPackageName;
        this.clock = clock;
    }

    @Override
    public Result send(String installationId, Message message, Instant expiresAt) {
        Duration ttl = Duration.between(clock.instant(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return new Result(Outcome.REJECTED, null);
        }
        var request = com.google.firebase.messaging.Message.builder()
                .setFid(installationId)
                .setNotification(Notification.builder().setTitle(message.title()).setBody(message.body()).build())
                .putAllData(message.data())
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(AndroidConfig.Priority.HIGH)
                        .setRestrictedPackageName(androidPackageName)
                        .setTtl(ttl.toMillis())
                        .setNotification(AndroidNotification.builder()
                                .setTag(message.data().get("eventId"))
                                .build())
                        .build())
                .build();

        var send = messaging.sendAsync(request);
        try {
            send.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return new Result(Outcome.ACCEPTED, null);
        } catch (TimeoutException ex) {
            send.cancel(true);
            return new Result(Outcome.RETRY, null);
        } catch (InterruptedException ex) {
            send.cancel(true);
            Thread.currentThread().interrupt();
            return new Result(Outcome.RETRY, null);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof FirebaseMessagingException failure) {
                return classify(failure);
            }
            log.warn("FCM send failed ({})", ex.getCause().getClass().getSimpleName());
            return new Result(Outcome.RETRY, null);
        }
    }

    private Result classify(FirebaseMessagingException failure) {
        var code = failure.getMessagingErrorCode();
        if (code == MessagingErrorCode.UNREGISTERED) {
            return new Result(Outcome.INVALID_INSTALLATION, null);
        }
        if (code == MessagingErrorCode.QUOTA_EXCEEDED || code == MessagingErrorCode.UNAVAILABLE
                || code == MessagingErrorCode.INTERNAL) {
            return new Result(Outcome.RETRY, retryAfter(failure.getHttpResponse()));
        }
        return switch (failure.getErrorCode()) {
            case ABORTED, DEADLINE_EXCEEDED, INTERNAL, RESOURCE_EXHAUSTED, UNAVAILABLE, UNKNOWN ->
                    new Result(Outcome.RETRY, retryAfter(failure.getHttpResponse()));
            default -> {
                log.warn("FCM rejected a send (platform code {}, messaging code {})", failure.getErrorCode(), code);
                yield new Result(Outcome.REJECTED, null);
            }
        };
    }

    private Duration retryAfter(IncomingHttpResponse response) {
        if (response == null) {
            return null;
        }
        for (var header : response.getHeaders().entrySet()) {
            if ("Retry-After".equalsIgnoreCase(header.getKey())) {
                Object value = header.getValue();
                if (value instanceof List<?> values) {
                    value = values.isEmpty() ? null : values.get(0);
                }
                return value == null ? null : parseRetryAfter(value.toString().strip());
            }
        }
        return null;
    }

    private Duration parseRetryAfter(String value) {
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(value)));
        } catch (NumberFormatException ignored) {
            try {
                var delay = Duration.between(clock.instant(), ZonedDateTime.parse(value,
                        DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
                return delay.isNegative() ? Duration.ZERO : delay;
            } catch (DateTimeParseException invalidDate) {
                return null;
            }
        }
    }
}
