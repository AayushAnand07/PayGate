package org.gateway.paygate.merchant.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.dto.SettlementBankDetails;
import org.gateway.paygate.common.dto.WebhookTarget;
import org.gateway.paygate.common.enums.MerchantStatus;
import org.gateway.paygate.common.exception.ResourceNotFoundException;
import org.gateway.paygate.merchant.api.MerchantLookupService;
import org.gateway.paygate.merchant.entity.Merchant;
import org.gateway.paygate.merchant.repository.MerchantRepository;
import org.gateway.paygate.merchant.repository.WebhookConfigRepository;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class MerchantLookupServiceImpl implements MerchantLookupService {
    private final MerchantRepository merchantRepository;
    private final WebhookConfigRepository merchantWebhookConfigRepository;
    private final BytesEncryptor bytesEncryptor;

    @Override
    public List<WebhookTarget> getActiveConfigsForEvent(UUID merchantId, String eventType) {
        return merchantWebhookConfigRepository.findByMerchant_IdAndEnabledTrue(merchantId)
                .stream()
                .filter(config -> config.isSubscribedTo(eventType))
                .map(config -> {
                    byte[] encryptedSecretBytes = Base64.getDecoder().decode(config.getWebhookSecretHash());
                    byte[] decryptedSecretBytes = bytesEncryptor.decrypt(encryptedSecretBytes);

                    return new WebhookTarget(config.getId(),
                            config.getTargetUrl(), new String(decryptedSecretBytes, StandardCharsets.UTF_8));
                }).toList();
    }

    @Override
    public List<UUID> ListActiveMerchantIds() {
        return merchantRepository.findByMerchantStatus(MerchantStatus.ACTIVE)
                .stream()
                .map(Merchant::getId)
                .toList();
    }

    @Override
    public SettlementBankDetails getSettlementBankDetail(UUID merchantId) {
      Merchant merchant = merchantRepository.findById(merchantId).orElseThrow(
              ()->new ResourceNotFoundException("Merchant",merchantId));
      return new SettlementBankDetails(
              merchant.getSettlementBankAccountID(),
              merchant.getSettlementBankifsc(),
              merchant.getGetSettlementBankAccountHolderName()
      );
    }

}
