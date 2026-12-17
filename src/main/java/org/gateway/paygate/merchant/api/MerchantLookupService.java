package org.gateway.paygate.merchant.api;

import org.gateway.paygate.common.dto.SettlementBankDetails;
import org.gateway.paygate.common.dto.WebhookTarget;

import java.util.List;
import java.util.UUID;

public interface MerchantLookupService {

    List<WebhookTarget> getActiveConfigsForEvent(UUID merchantId, String eventType);

    List<UUID> ListActiveMerchantIds();

    SettlementBankDetails getSettlementBankDetail(UUID merchantId);

}
