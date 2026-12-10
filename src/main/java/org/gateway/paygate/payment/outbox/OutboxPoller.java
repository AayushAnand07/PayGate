package org.gateway.paygate.payment.outbox;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.config.KafkaProperties;
import org.gateway.paygate.common.enums.OutboxStatus;
import org.gateway.paygate.payment.entity.OutboxEvent;
import org.gateway.paygate.payment.repository.OutboxEventRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPoller {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaProperties kafkaProperties;
    private final OutBoxResultHandler outBoxResultHandler;

    @Scheduled(fixedDelay = 5000)
    public void poll() {

        List<OutboxEvent> pendingEvent = outboxEventRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);

        for (OutboxEvent event : pendingEvent) {
            try {
                String topic = kafkaProperties.topicFor(event.getAggregateType());
                String key = getMerchantId(event.getPayload());

                Map<String, Object> envelope = Map.of(
                        "eventTypes", event.getEventType(),
                        "aggregateType", event.getAggregateType().name(),
                        "aggregateId", event.getAggregateId().toString(),
                        "data", event.getPayload()
                );
                kafkaTemplate.send(topic, key, envelope).get(5, TimeUnit.SECONDS);
                outBoxResultHandler.handleEventPublished(event);
            }
             catch (Exception e){
                    log.error("Error while polling outbox events, eventId: {}, attempts: {}",event.getId(),event.getAttempts());
                    outBoxResultHandler.handleEventFailed(event,e.getMessage());
                }
        }


    }


    private String getMerchantId(Map<String,Object> payload){
        Object value = payload.get("merchantId");
        return value != null ? value.toString() : "unknown";

    }

}
