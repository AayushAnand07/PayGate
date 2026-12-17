package org.gateway.paygate.operations.settlement;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.dto.SettlementBankDetails;
import org.gateway.paygate.common.entity.Money;
import org.gateway.paygate.common.enums.EventAggregateType;
import org.gateway.paygate.common.enums.SettlementStatus;
import org.gateway.paygate.common.exception.ResourceNotFoundException;
import org.gateway.paygate.merchant.api.MerchantLookupService;
import org.gateway.paygate.operations.entity.Settlement;
import org.gateway.paygate.operations.entity.SettlementPayment;
import org.gateway.paygate.operations.entity.SettlementPaymentId;
import org.gateway.paygate.operations.repository.SettlementPaymentRepository;
import org.gateway.paygate.operations.repository.SettlementRepository;
import org.gateway.paygate.operations.settlement.dto.BankTransferResult;
import org.gateway.paygate.payment.api.PaymentLookupService;
import org.gateway.paygate.payment.entity.Payment;
import org.gateway.paygate.payment.outbox.OutboxEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SettlementTransactionExecutor {
    private final PaymentLookupService paymentLookupService;
    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final MerchantLookupService merchantLookupService;
    private final BankTransferProcessor bankTransferProcessor;
    private final OutboxEventPublisher outboxEventPublisher;

    private static final double FEE = 0.02;
    private static final double GST = 0.18;

    public void processForMerchant(UUID merchantId, LocalDateTime settlementDate) {


            List<Payment> unsettledPayments = paymentLookupService.findUnsettledCapturedPayments(merchantId);
            Money gross = unsettledPayments.stream().map(Payment::getAmount).reduce(Money::add).orElseThrow();
            int fee = Math.toIntExact(Math.round(gross.getAmountUnits() * FEE));
            int gst = Math.toIntExact(Math.round(gross.getAmountUnits() * GST));

            Money feeAmount = Money.of(fee, gross.getCurrency());
            Money gstAmount = Money.of(gst, gross.getCurrency());
            Money netAmount = gross.subtract(feeAmount.subtract(gstAmount));
            Settlement settlement = Settlement.builder()
                    .merchantId(merchantId)
                    .grossAmount(gross)
                    .feeAmount(feeAmount)
                    .gstAmount(gstAmount)
                    .netAmount(netAmount)
                    .status(SettlementStatus.INITIATED)
                    .build();

            settlementRepository.save(settlement);
        try {
            List<SettlementPayment> links = new ArrayList<>();
            for (Payment p : unsettledPayments) {
                links.add(SettlementPayment.builder()
                        .id(new SettlementPaymentId(settlement.getId(), p.getId()))
                        .settlement(settlement)
                        .build());
            }
            log.info("Processing settlement transactions for merchantId={} on settlementDate={}", merchantId, settlementDate);

            settlementPaymentRepository.saveAll(links);
            SettlementBankDetails settlementBankDetails = merchantLookupService.getSettlementBankDetail(merchantId);
            BankTransferResult bankTransferResult = bankTransferProcessor.initiate(settlement.getId(), merchantId, netAmount, settlementBankDetails.accountNumber(), settlementBankDetails.ifsc());
            settlement.setStatus(SettlementStatus.TRANSFER_PENDING);
            settlement.setBankReference(bankTransferResult.registerationRef());

            settlementRepository.save(settlement);
        } catch (Exception e) {
            log.error("Settlement failed for settlementId : {}",settlement.getId());
          settlement.setStatus(SettlementStatus.FAILED);
          settlementRepository.save(settlement);
        }
    }

    @Transactional
    public void resolveTransfer(
            UUID settlementId,
            String errorCode,
            String errorDescription
    ) {

        Settlement settlement = settlementRepository.findById(settlementId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Settlement", settlementId)
                );

        if (settlement.getStatus() != SettlementStatus.TRANSFER_PENDING) {
            log.info("Settlement resolved, skipping for id: {}", settlement.getId());
            return;
        }

        if (errorCode == null) { // success
            settlement.setStatus(SettlementStatus.PROCESSED);
            settlement.setProcessedAt(LocalDateTime.now());
            settlementRepository.save(settlement);
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT,settlementId,"SETTLEMENT_PROCESSED",
                    Map.of(
                            "settlementId",settlementId,
                            "merchantId" , settlement.getMerchantId(),
                            "status",settlement.getStatus(),
                            "settlementAmount",settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency",settlement.getNetAmount().getCurrency())
                    );
        } else { // failed
            settlement.setStatus(SettlementStatus.FAILED);
            settlement.setFailureReason(errorCode + " : " + errorDescription);
            settlementRepository.save(settlement);
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT,settlementId,"SETTLEMENT_FAILED",
                    Map.of(
                            "settlementId",settlementId,
                            "merchantId" , settlement.getMerchantId(),
                            "status",settlement.getStatus(),
                            "settlementAmount",settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency",settlement.getNetAmount().getCurrency())
            );
        }
    }

}
