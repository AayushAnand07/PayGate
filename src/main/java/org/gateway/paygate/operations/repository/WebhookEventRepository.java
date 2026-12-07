package org.gateway.paygate.operations.repository;

import org.gateway.paygate.common.enums.WebhookEventStatus;
import org.gateway.paygate.operations.entity.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {
  List<WebhookEvent> findByStatusAndNextRetryAtBefore(WebhookEventStatus status, LocalDateTime nextRetryAt);
}
