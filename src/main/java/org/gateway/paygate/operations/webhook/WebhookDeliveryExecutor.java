package org.gateway.paygate.operations.webhook;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.enums.WebhookEventStatus;
import org.gateway.paygate.operations.entity.WebhookEvent;
import org.gateway.paygate.operations.repository.WebhookEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDeliveryExecutor {

        private final WebhookEventRepository webhookEventRepository;
        private final WebhookRetryQueue webhookRetryQueue;
        private final RestClient restClient;
        private final WebhookDlqRecorder webhookDlqRecorder;

        private static final List<Duration> BACKOFF_SCHEDULE = List.of(
                Duration.ofMinutes(1),
                Duration.ofMinutes(5),
                Duration.ofMinutes(30),
                Duration.ofHours(2),
                Duration.ofHours(8),
                Duration.ofHours(24)
        );

        private  final int MAX_ATTEMPTS = BACKOFF_SCHEDULE.size() + 1;
        @Value("${webhook.signature.header-name:X-PayGate-Signature}")
        private String signatureHeaderName;

        @Transactional
        public void deliverWebhookEvent(UUID eventId) {
            Optional<WebhookEvent> webhookEvent = webhookEventRepository.findById(eventId);
            if(webhookEvent.isEmpty()) {
                log.warn("Webhook event id={} not found.", eventId);
                return;
            }
            WebhookEvent event = webhookEvent.get();
            if (event.getStatus() == WebhookEventStatus.DELIVERED || event.getStatus() == WebhookEventStatus.DEAD) {
                log.info("Webhook event id={} already processed with status={}. Skipping delivery.", eventId, event.getStatus());
                return;
            }
            event.setAttempts(event.getAttempts() + 1);
            event.setLastAttemptedAt(LocalDateTime.now());
            try {
                // Simulate webhook delivery
               var response = restClient.post().uri(event.getTargetUrl())
                        .header(signatureHeaderName,event.getSignature())
                       .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "event", event.getEventType(),
                                "payload", event.getPayload()
                        ))
                        .retrieve()
                        .toBodilessEntity();
               int statusCode = response.getStatusCode().value();
               event.setLastResponseCode(statusCode);
               if(response.getStatusCode().is2xxSuccessful()) {
                   event.setStatus(WebhookEventStatus.DELIVERED);
                   event.setDeliveredAt(LocalDateTime.now());
                   webhookEventRepository.save(event);
                   return;
               }
               handleAttemptFailed(event,"HTTP" +statusCode);

                log.info("Successfully delivered webhook event id={}", eventId);
            } catch (RestClientException e) {
               event.setLastResponseBody(e.getMessage());
                handleAttemptFailed(event, e.getMessage());
                log.error("Error delivering webhook event id={}: {}", eventId, e.getMessage());
            }
        }

    private void handleAttemptFailed(WebhookEvent event, String error) {
            event.setLastResponseBody(error);
            if (event.getAttempts() >= MAX_ATTEMPTS) {
                event.setStatus(WebhookEventStatus.DEAD);
                //dlq recording
                webhookDlqRecorder.recordAfterAttemptsExhausted(event, error);
                log.warn("Webhook event id={} marked as DEAD after {} attempts.", event.getId(), event.getAttempts());
                return;
            }
            Duration backoffDuration = BACKOFF_SCHEDULE.get(event.getAttempts() - 1);
            LocalDateTime nextRetryAt = LocalDateTime.now().plus(backoffDuration);
            event.setStatus(WebhookEventStatus.FAILED);
            event.setNextRetryAt(nextRetryAt);
            webhookEventRepository.save(event);

            //webhookRetryQueue.enqueueIfAbsent(event.getId(), nextRetryAt);
            webhookRetryQueue.enqueue(event.getId(), nextRetryAt);
            log.info("Scheduled retry for webhook event id={} at {} after {} attempts.", event.getId(), nextRetryAt, event.getAttempts());
        }


}
