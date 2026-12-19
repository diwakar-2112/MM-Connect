package com.MM_CONNECT.api.push;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;

class PushNotificationWorkerTests {
    private final PushNotificationQueue queue = mock(PushNotificationQueue.class);
    private final PushSender sender = mock(PushSender.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final PushNotificationWorker worker = new PushNotificationWorker(queue, sender, transactions);

    @Test
    void sendsOnlyPublicCopyAndRoutingIdsAndCompletesAcceptedDelivery() {
        var job = dueDelivery(0);
        when(sender.send(eq(job.installationId()), any(), eq(job.expiresAt())))
                .thenReturn(new PushSender.Result(PushSender.Outcome.ACCEPTED, null));

        worker.sendDue();

        var payload = new PushSender.Message("Apna Rishta", "You have a new connection request.",
                Map.of("eventId", job.id().toString(), "type", "CONNECTION_REQUEST_RECEIVED",
                        "requestId", job.subjectId().toString()));
        verify(sender).send(job.installationId(), payload, job.expiresAt());
        verify(queue).complete(job.id());
        verify(queue, never()).retry(any(), any());
    }

    @Test
    void retriesJustTheFailedDeviceAndHonorsTheProviderBackoff() {
        var job = dueDelivery(1);
        when(sender.send(anyString(), any(), any()))
                .thenReturn(new PushSender.Result(PushSender.Outcome.RETRY, Duration.ofMinutes(9)));

        worker.sendDue();

        verify(queue).retry(job.id(), Duration.ofMinutes(9));
        verify(queue, never()).complete(any());
        verify(queue, never()).removeInvalidDevice(any());
    }

    @Test
    void removesAnInvalidInstallationAndItsQueuedDeliveries() {
        var job = dueDelivery(0);
        when(sender.send(anyString(), any(), any()))
                .thenReturn(new PushSender.Result(PushSender.Outcome.INVALID_INSTALLATION, null));

        worker.sendDue();

        verify(queue).removeInvalidDevice(job.deviceId());
        verify(queue, never()).retry(any(), any());
    }

    @Test
    void dropsDeliveryAfterTheLastRetry() {
        var job = dueDelivery(5);
        when(sender.send(anyString(), any(), any()))
                .thenReturn(new PushSender.Result(PushSender.Outcome.RETRY, null));

        worker.sendDue();

        verify(queue).complete(job.id());
        verify(queue, never()).retry(any(), any());
    }

    @Test
    void dropsAConnectionNoLongerVisibleBeforeCallingTheProvider() {
        var job = dueDelivery(0);
        when(queue.canSend(job)).thenReturn(false);

        worker.sendDue();

        verify(queue).complete(job.id());
        verifyNoInteractions(sender);
    }

    @Test
    void disabledQueueDoesNotWriteDeliveries() {
        var jdbc = mock(JdbcTemplate.class);
        new PushNotificationQueue(jdbc, false).enqueue(UUID.randomUUID(), PushEvent.PROFILE_APPROVED, UUID.randomUUID());
        verifyNoInteractions(jdbc);
    }

    private PushNotificationQueue.Delivery dueDelivery(int attempts) {
        var job = new PushNotificationQueue.Delivery(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "test-installation", PushEvent.CONNECTION_REQUEST_RECEIVED, UUID.randomUUID(), attempts,
                Instant.parse("2030-01-01T12:00:00Z"));
        when(transactions.getTransaction(any())).thenAnswer(ignored -> new SimpleTransactionStatus());
        when(queue.nextDue()).thenReturn(Optional.of(job)).thenReturn(Optional.empty());
        when(queue.canSend(job)).thenReturn(true);
        return job;
    }
}
