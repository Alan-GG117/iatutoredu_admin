package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Monedero digital. El saldo solo cambia junto con un MOVIMIENTO_MONEDERO dentro de la misma
 * transaccion y con la fila del monedero bloqueada. Las recargas son simuladas: se registran como
 * PAGO {@code TARJETA_SIMULADA} sin cobro real.
 */
@Service
public class WalletService {
    private final WalletPort wallets;
    private final PaymentPort payments;
    private final FinanceAccessPolicy access;
    private final Clock clock;

    @Autowired
    public WalletService(WalletPort wallets, PaymentPort payments, FinanceAccessPolicy access) {
        this(wallets, payments, access, Clock.systemDefaultZone());
    }

    WalletService(WalletPort wallets, PaymentPort payments, FinanceAccessPolicy access, Clock clock) {
        this.wallets = wallets;
        this.payments = payments;
        this.access = access;
        this.clock = clock;
    }

    @Transactional
    public WalletStatement wallet(CurrentUser user, Integer studentId) {
        access.requireReadAccess(user, studentId);
        return statement(wallets.ensureWallet(studentId));
    }

    @Transactional
    public WalletStatement topUp(CurrentUser user, BigDecimal amount) {
        Integer studentId = access.currentStudentId(user);
        requireValidAmount(amount);
        Wallet current = wallets.lockWallet(studentId);
        if (!current.canCredit(amount)) {
            throw new ApiException(HttpStatus.CONFLICT, "El abono excede el saldo maximo permitido del monedero.");
        }
        Wallet updated = current.credit(amount);
        LocalDateTime now = LocalDateTime.now(clock);
        payments.record(user.userId(), null, amount, PaymentMethod.TARJETA_SIMULADA, now);
        wallets.applyMovement(updated, MovementType.ABONO, amount, now);
        return statement(updated);
    }

    /**
     * Cargo (retencion) sobre el saldo: lo usan la compra de membresias y, en la fase 5, la reserva de
     * tutorias. No valida permisos; quien lo invoca ya debe haberlos validado.
     */
    @Transactional
    public WalletMovement charge(Integer studentId, BigDecimal amount) {
        requireValidAmount(amount);
        Wallet current = wallets.lockWallet(studentId);
        if (!current.canDebit(amount)) {
            throw new ApiException(HttpStatus.CONFLICT, "Saldo insuficiente en el monedero.");
        }
        return wallets.applyMovement(current.debit(amount), MovementType.CARGO, amount, LocalDateTime.now(clock));
    }

    private WalletStatement statement(Wallet wallet) {
        return new WalletStatement(wallet, wallets.findMovements(wallet.id()));
    }

    private static void requireValidAmount(BigDecimal amount) {
        if (!Wallet.isValidAmount(amount)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El monto debe ser mayor que cero y tener a lo mas dos decimales.");
        }
    }
}
