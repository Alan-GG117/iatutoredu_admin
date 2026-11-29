package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Historial de pagos (recargas con Stripe y compras de membresia) de un estudiante. */
@Service
public class PaymentService {
    private final PaymentPort payments;
    private final FinanceAccessPolicy access;

    public PaymentService(PaymentPort payments, FinanceAccessPolicy access) {
        this.payments = payments;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Payment> history(CurrentUser user, Integer studentId) {
        Integer userId = access.requireReadAccess(user, studentId);
        return payments.findByUserId(userId);
    }

    /** Pagos del estudiante autenticado, del mas reciente al mas antiguo. */
    @Transactional(readOnly = true)
    public List<Payment> myHistory(CurrentUser user) {
        access.currentStudentId(user);
        return payments.findByUserId(user.userId());
    }
}
