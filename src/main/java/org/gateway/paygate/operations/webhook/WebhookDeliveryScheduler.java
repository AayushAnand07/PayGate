package org.gateway.paygate.operations.webhook;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.enums.WebhookEventStatus;
import org.gateway.paygate.operations.entity.WebhookEvent;
import org.gateway.paygate.operations.repository.WebhookEventRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDeliveryScheduler {
    private final WebhookRetryQueue webhookRetryQueue;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookDeliveryExecutor webhookDeliveryExecutor;

    private ExecutorService virtualThreadExecutor;

    @PostConstruct
    public void init() {
        virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @PreDestroy
    public void shutdown() {
        if (virtualThreadExecutor != null) {
            virtualThreadExecutor.shutdown();
        }
    }

    private int batchSize = 100; // Number of events to process in each batch

    @Scheduled(fixedDelay = 1000)
    public void pollAndDeliver() {
        Set<UUID> due = webhookRetryQueue.pollDueEvents(batchSize);
        if(due.isEmpty()) return;

        for(UUID eventId : due) {
            try {
                virtualThreadExecutor.submit(() -> {

                    try {
                        webhookDeliveryExecutor.deliverWebhookEvent(eventId);
                    } catch (Exception e) {
                        log.error("Webhook delivery failed for eventId={}",
                                eventId, e);
                    }
                });

                //webhookDeliveryExecutor.deliverWebhookEvent(eventId);
              // This can block the process as for processing each event we are making a network call to the merchant's webhook endpoint.
             // We can make this process to work in background to avoid blocking the rest of the events in the for loop.
            } catch (Exception e) {
                log.error("Error delivering webhook event ",e);
            }
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void reconcileFromDatabase() {
        List<WebhookEvent> due = webhookEventRepository.findByStatusAndNextRetryAtBefore(WebhookEventStatus.PENDING, LocalDateTime.now());
       for(WebhookEvent event : due) {
           webhookRetryQueue.enqueueIfAbsent(event.getId(), event.getNextRetryAt());
       }

    }
}
