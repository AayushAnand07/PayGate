package org.gateway.paygate.merchant.repository;

import org.gateway.paygate.merchant.dto.response.WebhookConfigResponse;
import org.gateway.paygate.merchant.entity.MerchantWebhookConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookConfigRepository extends JpaRepository<MerchantWebhookConfig, UUID> {

    List<MerchantWebhookConfig> findByMerchant_Id(UUID merchantId);
    Optional<MerchantWebhookConfig> findByIdAndMerchant_Id(UUID webhookConfigId, UUID merchantId);

    List<MerchantWebhookConfig> findByMerchant_IdAndEnabledTrue(UUID merchantId);
}
