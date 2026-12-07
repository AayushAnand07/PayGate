package org.gateway.paygate.payment.service.impl;

import org.gateway.paygate.common.enums.*;
import org.gateway.paygate.payment.outbox.OutboxEventPublisher;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.exception.BusinessRuleViolationException;
import org.gateway.paygate.common.exception.ResourceNotFoundException;
import org.gateway.paygate.payment.dto.request.PaymentInitRequestDto;
import org.gateway.paygate.payment.dto.response.PaymentResponse;
import org.gateway.paygate.payment.entity.OrderRecord;
import org.gateway.paygate.payment.entity.Payment;
import org.gateway.paygate.payment.gateway.PaymentGatewayRouter;
import org.gateway.paygate.payment.gateway.dto.PaymentRequest;
import org.gateway.paygate.payment.gateway.dto.PaymentResult;
import org.gateway.paygate.payment.mapper.PaymentMapper;
import org.gateway.paygate.payment.repository.OrderRepository;
import org.gateway.paygate.payment.repository.PaymentRepository;
import org.gateway.paygate.payment.service.PaymentService;
import org.gateway.paygate.payment.statemachine.PaymentTransitionService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGatewayRouter paymentGatewayRouter;
    private final PaymentMapper paymentMapper;
    private final PaymentTransitionService paymentTransitionService;
    private final OutboxEventPublisher outboxEventPublisher;

    @Override
    @Transactional
    public PaymentResponse initiate(UUID merchantID, PaymentInitRequestDto request) {

//        OrderRecord orderRecord = orderRepository.findByIdAndMerchantId(request.orderId(), merchantID).orElseThrow(
//                ()-> new ResourceNotFoundException("Order not found ",request.orderId())
//        );

        //Adding Pessimistic Lock to avoid race condition when multiple payment initiation requests are made for the same order

        OrderRecord orderRecord = orderRepository.findByIdAndMerchantIdForUpdate(request.orderId(), merchantID).orElseThrow(
                ()-> new ResourceNotFoundException("Order not found ",request.orderId())
        );
        log.info("Order attempts from DB = {}", orderRecord.getAttempts());
        if(orderRecord.getOrderStatus()!= OrderStatus.CREATED && orderRecord.getOrderStatus()!= OrderStatus.ATTEMPTED){
            log.error("Order is not in a valid state for payment initiation. Order ID: {}, Current Status: {}", request.orderId(), orderRecord.getOrderStatus());
            throw new BusinessRuleViolationException("ORDER_NOT_PAYABLE","Order cannot accept pament in status: "+ orderRecord.getOrderStatus());

        }
        orderRecord.setOrderStatus(OrderStatus.ATTEMPTED);
        orderRecord.setAttempts(orderRecord.getAttempts()+1);
        Payment payment = Payment.builder()
                .order(orderRecord)
                .merchantId(merchantID)
                .amount(orderRecord.getAmount())
                .status(PaymentStatus.CREATED)
                .method(request.paymentMethod())
                .methodDetails(request.methodDetails())
                .build();
        payment = paymentRepository.save(payment);
        PaymentRequest paymentRequest =  new PaymentRequest(
                payment.getId(),
                orderRecord.getId(),
                merchantID,
                orderRecord.getAmount(),
                request.paymentMethod(),
                request.methodDetails()
        );
        paymentTransitionService.applyTransition(payment,PaymentEvent.AUTHORIZE_ATTEMPT);
       PaymentResult result = paymentGatewayRouter.initiate(paymentRequest);
        if(result instanceof PaymentResult.Pending pending) {
            payment.setProcessorReference(pending.registerationReference());
        }else if(result instanceof PaymentResult.Failure failure){
            paymentTransitionService.applyTransition(payment, PaymentEvent.AUTHORIZE_FAIL);
            payment.setErrorCode(failure.errorCode());
            payment.setErrorDescription(failure.errorDescription());
        }
        else if(result instanceof PaymentResult.Success success){
            return null;

        }

        payment =paymentRepository.save(payment);
        orderRepository.save(orderRecord);

        outboxEventPublisher.publish(EventAggregateType.ORDER, payment.getId(), "PAYMENT_CREATED",
                Map.of("orderId",orderRecord.getId().toString(),
                        "paymentId",payment.getId().toString(),
                        "merchantId", merchantID.toString(),
                        "paymentStatus" , payment.getStatus().name(),
                        "amount", orderRecord.getAmount().getAmountUnits(),
                        "currency", orderRecord.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod()
                )
        );

        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional()
    public PaymentResponse capture(UUID merchantId, UUID paymentId) {
//        Payment payment = paymentRepository.findByIdAndMerchantId(paymentId, merchantId).orElseThrow(
//                () -> new ResourceNotFoundException("Payment not found ", paymentId)
//        );

        Payment payment = paymentRepository.findByIdAndMerchantIdForUpdate(paymentId, merchantId).orElseThrow(
                () -> new ResourceNotFoundException("Payment not found ", paymentId)
        );

        paymentTransitionService.applyTransition(payment, PaymentEvent.CAPTURE_REQUEST);
        PaymentResult paymentResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);
        if(paymentResult instanceof  PaymentResult.Success success){
            paymentTransitionService.applyTransition(payment, PaymentEvent.CAPTURE_SUCCESS);
            payment.setCapturedAt(LocalDateTime.now());
            log.info("Payment captured successfully for paymentId: {}", paymentId);
        }else if(paymentResult instanceof PaymentResult.Failure failure){
            paymentTransitionService.applyTransition(payment, PaymentEvent.CAPTURE_FAIL);
            payment.setErrorCode(failure.errorCode());
            payment.setErrorDescription(failure.errorDescription());
            log.warn("Failed to capture payment for paymentId: {}", paymentId);
        }
        payment = paymentRepository.save(payment);
        outboxEventPublisher.publish(EventAggregateType.ORDER, payment.getId(), "PAYMENT_STATUS_CHANGE",
                Map.of("orderId",payment.getOrder().getId().toString(),
                        "paymentId",payment.getId().toString(),
                        "merchantId", merchantId.toString(),
                        "paymentStatus" , payment.getStatus().name(),
                        "amount", payment.getAmount().getAmountUnits(),
                        "currency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod()
                )
        );
        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional
    public void resolveAuthorization(UUID paymentId, boolean approve,
                                     String bankReference, String simBankErrorCode, String simulatedTransactionError) {
        //Payment payment = paymentRepository.findById(paymentId).orElseThrow(() -> new ResourceNotFoundException("Payment not found ", paymentId));
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow(() -> new ResourceNotFoundException("Payment not found ", paymentId));
        if(payment.getStatus()!= PaymentStatus.AUTHORIZING){
            log.warn("Payment {} is not in AUTHORIZING state. Current state: {}", paymentId, payment.getStatus());
            return;
        }
        OrderRecord orderRecord = payment.getOrder();
        if(approve){
            paymentTransitionService.applyTransition(payment, PaymentEvent.AUTHORIZE_SUCCESS);
            payment.setBankReference(bankReference);
            payment.setAuthorizedAt(LocalDateTime.now());

            paymentTransitionService.applyTransition(payment,PaymentEvent.CAPTURE_REQUEST);
            PaymentResult captureResult = paymentGatewayRouter.capture(payment.getMethod(), paymentId);

            if(captureResult instanceof PaymentResult.Success success){
                paymentTransitionService.applyTransition(payment, PaymentEvent.CAPTURE_SUCCESS);
                payment.setCapturedAt(LocalDateTime.now());
                orderRecord.setOrderStatus(OrderStatus.PAID);
            }
            else{
                paymentTransitionService.applyTransition(payment, PaymentEvent.CAPTURE_FAIL);
                if(captureResult instanceof PaymentResult.Failure failure){
                    payment.setErrorCode(failure.errorCode());
                    payment.setErrorDescription(failure.errorDescription());
                }
            }
        }
        else {
            paymentTransitionService.applyTransition(payment, PaymentEvent.AUTHORIZE_FAIL);
            payment.setErrorCode(simBankErrorCode);
            payment.setErrorDescription(simulatedTransactionError);
        }
        paymentRepository.save(payment);
        orderRepository.save(orderRecord);
        outboxEventPublisher.publish(EventAggregateType.ORDER, payment.getId(), "PAYMENT_STATUS_CHANGE",
                Map.of("orderId",payment.getOrder().getId().toString(),
                        "paymentId",payment.getId().toString(),
                        "merchantId", payment.getMerchantId().toString(),
                        "paymentStatus" , payment.getStatus().name(),
                        "amount", payment.getAmount().getAmountUnits(),
                        "currency", payment.getAmount().getCurrency(),
                        "paymentMethod", payment.getMethod()
                )
        );
    }
}
