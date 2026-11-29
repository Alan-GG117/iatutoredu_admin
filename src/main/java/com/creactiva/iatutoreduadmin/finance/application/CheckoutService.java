package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutCommand;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutSession;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.PaymentGatewayException;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentType;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Paso 1 del cobro con pasarela: el estudiante autenticado inicia una recarga de monedero o la compra de una
 * membresia. El monto lo calcula siempre el backend (precio de MEMBRESIA o monto de recarga validado). Se crea
 * la sesion de Checkout y se registra el PAGO {@code PENDIENTE}; no se toca saldo ni suscripcion: eso solo
 * ocurre al confirmarse el webhook firmado ({@link PaymentConfirmationService}).
 */
@Service
public class CheckoutService {
    /** Monto minimo que Stripe acepta para cobros en MXN. */
    public static final BigDecimal MIN_CHECKOUT_AMOUNT = new BigDecimal("10.00");
    public static final String META_USER_ID = "userId";
    public static final String META_STUDENT_ID = "studentId";
    public static final String META_PAYMENT_TYPE = "tipoPago";
    public static final String META_MEMBERSHIP_ID = "membershipId";
    private static final Logger LOG = LoggerFactory.getLogger(CheckoutService.class);

    private final PaymentGatewayPort gateway;
    private final PaymentPort payments;
    private final WalletPort wallets;
    private final MembershipPort memberships;
    private final FinanceAccessPolicy access;
    private final Clock clock;

    @Autowired
    public CheckoutService(PaymentGatewayPort gateway, PaymentPort payments, WalletPort wallets,
                           MembershipPort memberships, FinanceAccessPolicy access) {
        this(gateway, payments, wallets, memberships, access, Clock.systemDefaultZone());
    }

    CheckoutService(PaymentGatewayPort gateway, PaymentPort payments, WalletPort wallets, MembershipPort memberships,
                    FinanceAccessPolicy access, Clock clock) {
        this.gateway = gateway;
        this.payments = payments;
        this.wallets = wallets;
        this.memberships = memberships;
        this.access = access;
        this.clock = clock;
    }

    @Transactional
    public CheckoutSession startWalletTopUp(CurrentUser user, BigDecimal amount) {
        Integer studentId = access.currentStudentId(user);
        requireChargeableAmount(amount);
        BigDecimal balance = wallets.findByStudentId(studentId).map(Wallet::balance).orElse(BigDecimal.ZERO);
        if (!new Wallet(null, studentId, balance).canCredit(amount)) {
            throw new ApiException(HttpStatus.CONFLICT, "El abono excede el saldo maximo permitido del monedero.");
        }
        Map<String, String> metadata = metadata(user, studentId, PaymentType.RECARGA_MONEDERO);
        return start(user, null, amount, "Recarga de monedero iaTutorEDU", metadata);
    }

    @Transactional
    public CheckoutSession startMembershipPurchase(CurrentUser user, Integer membershipId) {
        Integer studentId = access.currentStudentId(user);
        Membership membership = memberships.findById(membershipId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No se encontro la membresia."));
        requireChargeableAmount(membership.price());
        Map<String, String> metadata = metadata(user, studentId, PaymentType.MEMBRESIA);
        metadata.put(META_MEMBERSHIP_ID, membership.id().toString());
        return start(user, membership.id(), membership.price(), "Membresia " + membership.name(), metadata);
    }

    /**
     * La sesion se crea antes de escribir en la base: si la insercion fallara, la sesion huerfana expira sin
     * cobro y el webhook de una sesion desconocida se ignora.
     */
    private CheckoutSession start(CurrentUser user, Integer membershipId, BigDecimal amount, String description,
                                  Map<String, String> metadata) {
        CheckoutSession session;
        try {
            session = gateway.createCheckoutSession(new CheckoutCommand(amount, Payment.DEFAULT_CURRENCY,
                    description, user.userId().toString(), metadata));
        } catch (PaymentGatewayException exception) {
            if (exception.isNotConfigured()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "La pasarela de pagos no esta configurada.");
            }
            LOG.error("No se pudo crear la sesion de Checkout del usuario {}", user.userId(), exception);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "No se pudo iniciar el pago con la pasarela.");
        }
        payments.recordPending(user.userId(), membershipId, amount, Payment.DEFAULT_CURRENCY, PaymentMethod.STRIPE,
                LocalDateTime.now(clock), session.sessionId());
        return session;
    }

    private static Map<String, String> metadata(CurrentUser user, Integer studentId, PaymentType type) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put(META_USER_ID, user.userId().toString());
        metadata.put(META_STUDENT_ID, studentId.toString());
        metadata.put(META_PAYMENT_TYPE, type.name());
        return metadata;
    }

    private static void requireChargeableAmount(BigDecimal amount) {
        if (!Wallet.isValidAmount(amount) || amount.compareTo(Wallet.MAX_BALANCE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El monto debe ser mayor que cero y tener a lo mas dos decimales.");
        }
        if (amount.compareTo(MIN_CHECKOUT_AMOUNT) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El monto minimo para pagar con tarjeta es de " + MIN_CHECKOUT_AMOUNT + " MXN.");
        }
    }
}
