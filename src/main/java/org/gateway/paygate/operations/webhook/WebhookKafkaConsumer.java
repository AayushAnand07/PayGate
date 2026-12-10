package org.gateway.paygate.operations.webhook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.gateway.paygate.common.dto.WebhookTarget;
import org.gateway.paygate.common.enums.WebhookEventStatus;
import org.gateway.paygate.common.util.SignerUtil;
import org.gateway.paygate.merchant.api.MerchantLookupService;
import org.gateway.paygate.operations.entity.WebhookEvent;
import org.gateway.paygate.operations.repository.WebhookEventRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookKafkaConsumer {
    private final MerchantLookupService merchantWebhookApi;
    private final ObjectMapper objectMapper;
    private final SignerUtil signatureUtils;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookRetryQueue webhookRetryQueue;
    private final WebhookDlqRecorder webhookDlqRecorder;

    @KafkaListener(topics = {
            "${app.kafka.topics.payments:payments.events}",
            "${app.kafka.topics.orders:orders.events}",
            "${app.kafka.topics.refunds:refunds.events}",
            "${app.kafka.topics.settlements:settlements.events}"
    })
    public void onWebhookEvent(ConsumerRecord<String, Map<String, Object>> record, Acknowledgment ack) {
        try {
            Map<String, Object> message = record.value();
            Map<String, Object> data = (Map<String, Object>) message.get("data");
            String eventType = (String) message.get("eventTypes");

            Object merchantIdRaw = data.get("merchantId");
            if (merchantIdRaw == null) {
                log.warn("Received webhook event without merchantId: {}", eventType);
                ack.acknowledge();
                return;
            }

            UUID merchantId = UUID.fromString((String) merchantIdRaw);

            List<WebhookTarget> targets = merchantWebhookApi.getActiveConfigsForEvent(merchantId, eventType);
            if (targets.isEmpty()) {
                log.debug("No active webhook configurations found for merchantId: {}, eventTypes: {}", merchantId, eventType);
                ack.acknowledge();
                return;
            }
            Map<String, Object> signatureData = Map.of(
                    "event", eventType,
                    "payload", data
            );
            String signatureJson = objectMapper.writeValueAsString(signatureData);
            for (WebhookTarget target : targets) {
                String signature = signatureUtils.sign(signatureJson, target.webhookSecret());
                WebhookEvent webhookEvent = WebhookEvent.builder()
                        .merchantId(merchantId)
                        .eventType(eventType)
                        .payload(data)
                        .targetUrl(target.targetUrl())
                        .signature(signature)
                        .status(WebhookEventStatus.PENDING)
                        .nextRetryAt(LocalDateTime.now())
                        .build();

                webhookEvent = webhookEventRepository.save(webhookEvent);
                log.info("Received webhook event for merchantId: {}, eventTypes: {}, targetUrl: {}", merchantId, eventType, target.targetUrl());

                webhookRetryQueue.enqueue(webhookEvent.getId(), webhookEvent.getNextRetryAt());

            }
            ack.acknowledge();
        }
        catch (DataAccessException | CannotCreateTransactionException dbDown){
            log.error("Database is down, cannot process webhook event. Will retry later. Error: {}", dbDown.getMessage(), dbDown);

        }
        catch (Exception e) {
            log.error("Error processing webhook event: {}", e.getMessage(), e);
            webhookDlqRecorder.recordConsumerFailed(record,e.getMessage());
            ack.acknowledge(); // Acknowledge to avoid reprocessing the same message
        }
    }
}
