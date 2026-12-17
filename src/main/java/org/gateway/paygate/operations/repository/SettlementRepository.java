package org.gateway.paygate.operations.repository;


import org.gateway.paygate.common.enums.SettlementStatus;
import org.gateway.paygate.operations.entity.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementRepository extends JpaRepository<Settlement, UUID> {
    List<Settlement> findBySettlementStatus(SettlementStatus settlementStatus);

}
