package org.gateway.paygate.merchant.repository;

import org.gateway.paygate.common.enums.MerchantStatus;
import org.gateway.paygate.merchant.entity.Merchant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MerchantRepository extends JpaRepository<Merchant, UUID> {

    boolean existsByEmail(String email);

   List<Merchant> findByMerchantStatus(MerchantStatus merchantStatus);
}
