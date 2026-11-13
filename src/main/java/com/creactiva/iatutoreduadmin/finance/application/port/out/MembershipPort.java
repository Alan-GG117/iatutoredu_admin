package com.creactiva.iatutoreduadmin.finance.application.port.out;

import com.creactiva.iatutoreduadmin.finance.domain.Membership;

import java.util.List;
import java.util.Optional;

public interface MembershipPort {
    List<Membership> findAll();
    Optional<Membership> findById(Integer id);
    Membership save(Membership membership);
    void deleteById(Integer id);
    /** Indica si algun PAGO referencia la membresia. */
    boolean hasPayments(Integer id);
}
