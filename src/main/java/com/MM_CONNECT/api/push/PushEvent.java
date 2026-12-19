package com.MM_CONNECT.api.push;

import java.util.Map;
import java.util.UUID;

public enum PushEvent {
    CONNECTION_REQUEST_RECEIVED("You have a new connection request.", "requestId"),
    CONNECTION_REQUEST_ACCEPTED("Your connection request was accepted.", "requestId"),
    PROFILE_APPROVED("Your profile was approved.", "reviewId"),
    PROFILE_CHANGES_REQUIRED("Your profile review has an update.", "reviewId");

    private final String body;
    private final String subjectKey;

    PushEvent(String body, String subjectKey) {
        this.body = body;
        this.subjectKey = subjectKey;
    }

    PushSender.Message message(UUID deliveryId, UUID subjectId) {
        return new PushSender.Message("Apna Rishta", body,
                Map.of("eventId", deliveryId.toString(), "type", name(), subjectKey, subjectId.toString()));
    }
}
