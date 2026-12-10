package org.gateway.paygate.operations.webhook;



import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.gateway.paygate.common.enums.WebhookEventStatus;
import org.gateway.paygate.operations.entity.DlqEvent;
import org.gateway.paygate.operations.entity.WebhookEvent;
import org.gateway.paygate.operations.repository.DlqEventRepository;
import org.gateway.paygate.operations.repository.WebhookEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDlqRecorder {

    private final DlqEventRepository dlqEventRepository;
    private final WebhookEventRepository webhookEventRepository;


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAfterAttemptsExhausted(WebhookEvent event, String finalErrorMessage) {
        log.info("Recording webhook event to DLQ after exhausting attempts. eventId={} reason={}", event.getId(), finalErrorMessage);
        event.setStatus(WebhookEventStatus.DEAD);
        webhookEventRepository.save(event);

        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(event)
                .merchantId(event.getMerchantId())
                .finalError(finalErrorMessage)
                .payload(event.getPayload())
                .build();
        dlqEventRepository.save(dlqEvent);
    }

    public void recordConsumerFailed(ConsumerRecord<String, Map<String, Object>> record, String err) {
        log.info("Recording webhook event to DLQ due to consumer failure. topic={} partition={} offset={} reason={}",
                record.topic(), record.partition(), record.offset(), err);

        Map<String , Object> messageMap = record.value();
        UUID merchantId = null;
        try {
            Map<String, Object> data = (Map<String, Object>) messageMap.get("data");
            Object merchantIdRaw = data!=null? data.get("merchantId"):null;
            if (merchantIdRaw != null) {
                merchantId = UUID.fromString(merchantIdRaw.toString());
            }
        } catch (Exception e) {
            log.error("Failed to extract merchantId from webhook event for DLQ recording. topic={} partition={} offset={} error={}",
                    record.topic(), record.partition(), record.offset(), e.getMessage(), e);

        }

        DlqEvent dlqEvent = DlqEvent.builder()
                .webhookEvent(null) // WebhookEvent is not available in this context
                .merchantId(merchantId) // Merchant ID is not available in this context
                .finalError(err)
                .payload(messageMap!= null? messageMap:Map.of())
                .build();
        dlqEventRepository.save(dlqEvent);

    }
}
