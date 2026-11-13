package com.creactiva.iatutoreduadmin.finance.application.port.out;

import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentPort {
    Payment record(Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                   LocalDateTime paidAt);

    /** Pagos del usuario, del mas reciente al mas antiguo. */
    List<Payment> findByUserId(Integer userId);

    /** Ultimo pago con membresia del usuario; define la suscripcion vigente. */
    Optional<Payment> findLatestMembershipPayment(Integer userId);
}
