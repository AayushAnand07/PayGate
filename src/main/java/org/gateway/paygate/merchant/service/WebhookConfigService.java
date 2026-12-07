package org.gateway.paygate.merchant.service;

import org.gateway.paygate.merchant.dto.request.UpdateWebhookConfigRequest;
import org.gateway.paygate.merchant.dto.response.WebhookConfigResponse;

import java.util.List;
import java.util.UUID;

public interface WebhookConfigService {
    WebhookConfigResponse create(UUID merhcantId, UpdateWebhookConfigRequest request);
    List<WebhookConfigResponse> list(UUID merchantId);
    WebhookConfigResponse getById(UUID merchantId, UUID webhookConfigId);
    WebhookConfigResponse update(UUID merchantId, UUID webhookConfigId, UpdateWebhookConfigRequest request);
    void delete(UUID merchantId, UUID webhookConfigId);

}
