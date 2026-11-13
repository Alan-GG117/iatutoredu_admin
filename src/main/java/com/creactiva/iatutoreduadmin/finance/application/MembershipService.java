package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Catalogo de membresias. Cualquier usuario autenticado lo consulta; solo ADMIN lo gestiona.
 * Una membresia ya comprada no se elimina ni cambia su duracion, porque la vigencia de las
 * suscripciones existentes se calcula con ella.
 */
@Service
public class MembershipService {
    private final MembershipPort memberships;
    private final FinanceAccessPolicy access;

    public MembershipService(MembershipPort memberships, FinanceAccessPolicy access) {
        this.memberships = memberships;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Membership> list() {
        return memberships.findAll();
    }

    @Transactional(readOnly = true)
    public Membership get(Integer id) {
        return find(id);
    }

    @Transactional
    public Membership create(CurrentUser user, String name, BigDecimal price, Integer durationDays) {
        access.requireAdmin(user);
        validate(price, durationDays);
        return memberships.save(new Membership(null, name.trim(), price, durationDays));
    }

    @Transactional
    public Membership update(CurrentUser user, Integer id, String name, BigDecimal price, Integer durationDays) {
        access.requireAdmin(user);
        validate(price, durationDays);
        Membership current = find(id);
        if (current.durationDays() != durationDays && memberships.hasPayments(id)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "No se puede cambiar la duracion de una membresia que ya fue comprada.");
        }
        return memberships.save(new Membership(id, name.trim(), price, durationDays));
    }

    @Transactional
    public void delete(CurrentUser user, Integer id) {
        access.requireAdmin(user);
        find(id);
        if (memberships.hasPayments(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "No se puede eliminar una membresia que ya fue comprada.");
        }
        memberships.deleteById(id);
    }

    private Membership find(Integer id) {
        return memberships.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro la membresia."));
    }

    private static void validate(BigDecimal price, Integer durationDays) {
        if (!Wallet.isValidAmount(price) || price.compareTo(Wallet.MAX_BALANCE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El precio debe ser mayor que cero y tener a lo mas dos decimales.");
        }
        if (durationDays == null || durationDays <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La duracion debe ser de al menos un dia.");
        }
    }
}
