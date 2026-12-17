package org.gateway.paygate.operations.settlement;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.enums.SettlementStatus;
import org.gateway.paygate.common.util.RandomizerUtil;
import org.gateway.paygate.operations.entity.Settlement;
import org.gateway.paygate.operations.repository.SettlementRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class BankSettlementCallbackSimulator {
    private final SettlementRepository settlementRepository;
    private final SettlementTransactionExecutor settlementTransactionExecutor;

    @Scheduled(fixedDelayString = "5000")
    public void processCallbacks() {
        List<Settlement> settlements =
                settlementRepository.findBySettlementStatus(SettlementStatus.TRANSFER_PENDING);

        if (settlements.isEmpty()) return;

        for (Settlement settlement : settlements) {
            simulateCallback(settlement);
        }
    }

    private void simulateCallback(Settlement settlement) {
        log.info("Initia ting settlement callback for settlementId: {}",
                settlement.getId());

        String utrNumber = "UTR_" + RandomizerUtil.randomBase64(12);

        settlementTransactionExecutor.resolveTransfer(
                settlement.getId(),
        null,
    null);
    }
}
