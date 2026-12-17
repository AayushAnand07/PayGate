package org.gateway.paygate.operations.settlement;

import org.gateway.paygate.common.entity.Money;
import org.gateway.paygate.operations.settlement.dto.BankTransferResult;

import java.util.UUID;

public interface BankTransferProcessor {
    BankTransferResult initiate(UUID settlementId , UUID merchantId , Money amount , String bankAccount , String ifsc);

}
