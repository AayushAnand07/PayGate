package org.gateway.paygate.merchant.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateWebhookConfigRequest (
        @NotBlank(message = "Webhook URL is required")
        @Size(max = 2000, message = "Webhook URL must not exceed 2000 characters")
        @Pattern(regexp = "^(https?://).+", message = "Webhook URL must be a valid URL starting with http:// or https://")
        String targetUrl,

        @Size(max = 1000)
        String eventTypes
)
{


}
