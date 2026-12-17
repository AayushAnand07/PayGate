package org.gateway.paygate.operations.settlement;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.entity.Money;
import org.gateway.paygate.common.util.RandomizerUtil;
import org.gateway.paygate.operations.settlement.dto.BankTransferResult;
import org.springframework.stereotype.Component;

import java.util.UUID;


@Slf4j
@Component
@RequiredArgsConstructor
public class BankTransferProcessorImpl implements BankTransferProcessor{

    @Override
    public BankTransferResult initiate(UUID settlementId, UUID merchantId,
                                       Money amount, String bankAccount, String ifsc) {

        String registerationRef = "TXN_" + RandomizerUtil.randomBase64(12);
        log.debug("Bank transfer call completed for settlementId: {}, registerationRef: {}",settlementId,registerationRef);

        return new BankTransferResult(registerationRef);
    }
}
