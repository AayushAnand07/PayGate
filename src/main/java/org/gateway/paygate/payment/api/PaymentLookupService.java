package org.gateway.paygate.payment.api;


import org.gateway.paygate.payment.entity.Payment;

import java.util.List;
import java.util.UUID;

public interface PaymentLookupService {

    List<Payment> findUnsettledCapturedPayments(UUID merchantId);

}
