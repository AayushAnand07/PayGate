package org.gateway.paygate.payment.outbox;


import lombok.RequiredArgsConstructor;
import org.gateway.paygate.common.enums.EventAggregateType;
import org.gateway.paygate.payment.entity.OutboxEvent;
import org.gateway.paygate.payment.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class OutboxEventPublisher {
    private final OutboxEventRepository outboxEventRepository;

    public void publish(EventAggregateType eventAggregateType , UUID aggregateId , String eventType, Map<String,Object> payload){

        OutboxEvent outboxEvent = OutboxEvent.builder()
                .aggregateType(eventAggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(payload)
                .build();
        outboxEventRepository.save(outboxEvent);

    }
}
