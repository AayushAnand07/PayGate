package org.gateway.paygate.payment.statemachine;


import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.gateway.paygate.common.enums.PaymentActor;
import org.gateway.paygate.common.enums.PaymentEvent;
import org.gateway.paygate.common.enums.PaymentStatus;
import org.gateway.paygate.payment.entity.Payment;
import org.gateway.paygate.payment.entity.PaymentTransitionLog;
import org.gateway.paygate.payment.repository.PaymentTransitionLogRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class PaymentTransitionService {

    private final PaymentTransitionLogRepository paymentTransitionLogRepository;
    private final PaymentStateMachine paymentStateMachine;

    public PaymentStatus applyTransition(Payment payment, PaymentEvent event) {
       PaymentStatus next = paymentStateMachine.transition(payment.getStatus(), event);
       PaymentTransitionLog log = PaymentTransitionLog.builder()
                .payment(payment)
                .fromStatus(payment.getStatus())
                .event(event)
                .toStatus(next)
                .actor(PaymentActor.SYSTEM)
                .occurredAt(LocalDateTime.now())
                .build();
        payment.setStatus(next);
        paymentTransitionLogRepository.save(log);
        return next;
    }
}
