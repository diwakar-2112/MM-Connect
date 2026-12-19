package com.MM_CONNECT.api.push;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

public interface PushSender {
    // The provider adapter sets a bounded request deadline and caps message TTL at expiresAt.
    Result send(String installationId, Message message, Instant expiresAt);

    record Message(String title, String body, Map<String, String> data) {}

    record Result(Outcome outcome, Duration retryAfter) {}

    enum Outcome {
        ACCEPTED, INVALID_INSTALLATION, RETRY, REJECTED
    }
}
