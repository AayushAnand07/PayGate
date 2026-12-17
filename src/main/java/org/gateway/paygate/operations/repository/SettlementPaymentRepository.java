package org.gateway.paygate.operations.repository;

import org.gateway.paygate.operations.entity.SettlementPayment;
import org.gateway.paygate.operations.entity.SettlementPaymentId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment , SettlementPaymentId> {

}
