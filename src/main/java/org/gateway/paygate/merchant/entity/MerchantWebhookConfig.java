package org.gateway.paygate.merchant.entity;


import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.gateway.paygate.common.entity.BaseEntity;

import java.util.UUID;

@Builder
@Entity
@Getter
@Setter
@Table(name = "merchant_webhook_config" , indexes = {
        @Index(name = "idx_merchant_webhook_config_merchant_id", columnList = "merchant_id, enabled")
})
public class MerchantWebhookConfig extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @Column(nullable = false, length = 500)
    private String targetUrl; // mercantwebsite.com/webhook/success

    @Column(length = 255)
    private String webhookSecretHash;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 255)
    private String eventTypes;


    public boolean isSubscribedTo(String eventType) {
        if (eventTypes == null || eventTypes.isBlank()) {
            return true;
        }

        for (String type : eventTypes.split(",")) {
            String trimmed = type.trim();

            if (trimmed.equalsIgnoreCase("ALL")
                    || trimmed.equalsIgnoreCase(eventType)) {
                return true;
            }
        }

        return false;
    }


}
