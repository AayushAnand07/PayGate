package org.gateway.paygate.merchant.service.impl;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.common.exception.ResourceNotFoundException;
import org.gateway.paygate.common.util.RandomizerUtil;
import org.gateway.paygate.merchant.api.MerchantWebhookApi;
import org.gateway.paygate.merchant.dto.request.UpdateWebhookConfigRequest;
import org.gateway.paygate.merchant.dto.response.WebhookConfigResponse;
import org.gateway.paygate.common.dto.WebhookTarget;
import org.gateway.paygate.merchant.entity.Merchant;
import org.gateway.paygate.merchant.entity.MerchantWebhookConfig;
import org.gateway.paygate.merchant.mapper.WebhookConfigMapper;
import org.gateway.paygate.merchant.repository.MerchantRepository;
import org.gateway.paygate.merchant.repository.WebhookConfigRepository;
import org.gateway.paygate.merchant.service.WebhookConfigService;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class WebhookConfigServiceImpl implements WebhookConfigService, MerchantWebhookApi {

    private final MerchantRepository merhcantRepository;
    private final WebhookConfigRepository merchantWebhookConfigRepository;
    private final BytesEncryptor bytesEncryptor;
    private final WebhookConfigMapper webhookConfigMapper;

    @Override
    @Transactional
    public WebhookConfigResponse create(UUID merhcantId, UpdateWebhookConfigRequest request) {
        Merchant merchant = merhcantRepository.findById(merhcantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant", merhcantId));

        String rawSecret = RandomizerUtil.randomBase64(32);
        byte[] encryptedSecretBytes = bytesEncryptor.encrypt(rawSecret.getBytes(StandardCharsets.UTF_8));
        String encryptedSecret = Base64.getEncoder().encodeToString(bytesEncryptor.encrypt(encryptedSecretBytes));
        MerchantWebhookConfig config = MerchantWebhookConfig.builder()
                .merchant(merchant)
                .targetUrl(request.targetUrl())
                .enabled(true)
                .eventTypes(request.eventTypes())
                .webhookSecretHash(encryptedSecret)
                .build();

        config = merchantWebhookConfigRepository.save(config);
        return webhookConfigMapper.toResponse(config, rawSecret);
    }


    @Override
    public List<WebhookConfigResponse> list(UUID merchantId) {
        return merchantWebhookConfigRepository.findByMerchant_Id(merchantId).stream().
                map(config -> webhookConfigMapper.toResponse(config, null)).toList();
    }

    @Override
    public WebhookConfigResponse getById(UUID merchantId, UUID webhookConfigId) {
        MerchantWebhookConfig config = merchantWebhookConfigRepository.findByIdAndMerchant_Id(webhookConfigId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("WebhookConfig", webhookConfigId));
        return webhookConfigMapper.toResponse(config, null);
    }

    @Override
    @Transactional
    public WebhookConfigResponse update(UUID merchantId, UUID webhookConfigId, UpdateWebhookConfigRequest request) {
        MerchantWebhookConfig config = requireOwnedConfig(merchantId, webhookConfigId);
        config.setTargetUrl(request.targetUrl());
        config.setEventTypes(request.eventTypes());
        log.info("Updating webhook config {} for merchant {}", webhookConfigId, merchantId);
        return webhookConfigMapper.toResponse(config, null);
    }

    @Override
    @Transactional
    public void delete(UUID merchantId, UUID webhookConfigId) {
        MerchantWebhookConfig config = requireOwnedConfig(merchantId, webhookConfigId);
        merchantWebhookConfigRepository.delete(config);
        log.info("Deleted webhook config {} for merchant {}", webhookConfigId, merchantId);

    }

    private MerchantWebhookConfig requireOwnedConfig(UUID merchantId, UUID configId) {
        return merchantWebhookConfigRepository.findByIdAndMerchant_Id(configId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("MerchantWebhookConfig", configId));
    }

    @Override
    public List<WebhookTarget> getActiveConfigsForEvent(UUID merchantId, String eventType) {
        return merchantWebhookConfigRepository.findByMerchant_IdAndEnabledTrue(merchantId)
                .stream()
                .filter(config -> config.isSubscribedTo(eventType))
                .map(config -> {
                    byte[] decryptedSecretBytes = bytesEncryptor.decrypt(config.getWebhookSecretHash().getBytes(StandardCharsets.UTF_8));

                    return new WebhookTarget(config.getId(),
                            config.getTargetUrl(), new String(decryptedSecretBytes, StandardCharsets.UTF_8));
                }).toList();
    }

}
