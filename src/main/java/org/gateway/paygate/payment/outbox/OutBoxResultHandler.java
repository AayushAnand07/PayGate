package org.gateway.paygate.payment.outbox;


import lombok.RequiredArgsConstructor;
import org.gateway.paygate.common.enums.OutboxStatus;
import org.gateway.paygate.payment.entity.OutboxEvent;
import org.gateway.paygate.payment.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class OutBoxResultHandler {

    private final OutboxEventRepository outboxEventRepository;


    @Transactional
    public void handleEventPublished(OutboxEvent event) {
        event.setStatus(OutboxStatus.PUBLISHED);
        event.setPublishedAt(LocalDateTime.now());
        outboxEventRepository.save(event);

    }

    @Transactional
    public void handleEventFailed(OutboxEvent event, String errorMessage) {
        event.setAttempts(event.getAttempts() + 1);
        event.setLastError(errorMessage.length()<1000 ? errorMessage :errorMessage.substring(0,1000));
        if(event.getAttempts()>= 3){
            event.setStatus(OutboxStatus.FAILED);
        }
        outboxEventRepository.save(event);
    }
}
