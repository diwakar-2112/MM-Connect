package com.MM_CONNECT.api.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;

@Component
@ConditionalOnProperty(prefix = "app.push-notifications", name = "enabled", havingValue = "true")
public class PushNotificationWorker {
    private static final Logger log = LoggerFactory.getLogger(PushNotificationWorker.class);
    private static final int MAX_ATTEMPTS = 6;
    private static final int MAX_BATCH = 5;

    private final PushNotificationQueue queue;
    private final PushSender sender;
    private final TransactionTemplate transactions;

    public PushNotificationWorker(PushNotificationQueue queue, PushSender sender,
                                  PlatformTransactionManager transactionManager) {
        this.queue = queue;
        this.sender = sender;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelay = 2_000)
    public void sendDue() {
        for (int processed = 0; processed < MAX_BATCH; processed++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> sendNext()))) {
                return;
            }
        }
    }

    @Scheduled(fixedDelay = 60_000)
    public void discardExpired() {
        queue.discardExpired();
    }

    private boolean sendNext() {
        var next = queue.nextDue();
        if (next.isEmpty()) {
            return false;
        }
        var delivery = next.get();
        if (!queue.canSend(delivery)) {
            queue.complete(delivery.id());
            return true;
        }

        var message = delivery.event().message(delivery.id(), delivery.subjectId());
        var result = sender.send(delivery.installationId(), message, delivery.expiresAt());
        switch (result.outcome()) {
            case ACCEPTED -> queue.complete(delivery.id());
            case INVALID_INSTALLATION -> queue.removeInvalidDevice(delivery.deviceId());
            case RETRY -> retry(delivery, result.retryAfter());
            case REJECTED -> {
                log.warn("Push provider rejected delivery {} ({})", delivery.id(), delivery.event());
                queue.complete(delivery.id());
            }
        }
        return true;
    }

    private void retry(PushNotificationQueue.Delivery delivery, Duration retryAfter) {
        if (delivery.attempts() + 1 >= MAX_ATTEMPTS) {
            log.warn("Push delivery {} exhausted its attempts ({})", delivery.id(), delivery.event());
            queue.complete(delivery.id());
            return;
        }
        Duration delay = Duration.ofMinutes(1L << delivery.attempts());
        if (retryAfter != null && retryAfter.compareTo(delay) > 0) {
            delay = retryAfter;
        }
        queue.retry(delivery.id(), delay);
    }
}
