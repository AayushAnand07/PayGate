package org.gateway.paygate.operations.webhook;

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

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDeliveryScheduler {
    private final WebhookRetryQueue webhookRetryQueue;
    private final WebhookEventRepository webhookEventRepository;

    private int batchSize = 100; // Number of events to process in each batch

    @Scheduled(fixedDelay = 1000)
    public void pollAndDeliver() {
        Set<UUID> due = webhookRetryQueue.pollDueEvents(batchSize);
        if(due.isEmpty()) return;



    }

    @Scheduled(fixedDelay = 10000)
    public void reconcileFromDatabase() {
        List<WebhookEvent> due = webhookEventRepository.findByStatusAndNextRetryAtBefore(WebhookEventStatus.PENDING, LocalDateTime.now());
       for(WebhookEvent event : due) {
           webhookRetryQueue.enqueueIfAbsent(event.getId(), event.getNextRetryAt());
       }

    }
}
