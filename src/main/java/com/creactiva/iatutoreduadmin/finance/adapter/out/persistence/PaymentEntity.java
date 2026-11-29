package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Registro de PAGO. Usuario, membresia, monto, moneda, metodo y sesion de Stripe no cambian nunca; solo un pago
 * {@code PENDIENTE} de la pasarela transita una vez a COMPLETADO (fijando PaymentIntent y fecha) o a FALLIDO.
 */
@Entity
@Table(name = "PAGO")
public class PaymentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_pago")
    private Integer id;
    @Column(name = "id_usuario", nullable = false, updatable = false)
    private Integer userId;
    @Column(name = "id_membresia", updatable = false)
    private Integer membershipId;
    @Column(name = "monto", nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(name = "moneda", nullable = false, updatable = false, length = 10)
    private String currency;
    /** VARCHAR(50) en el esquema; se fija el tipo para que Hibernate no espere un ENUM nativo de MySQL. */
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "metodo_pago", nullable = false, updatable = false, length = 50)
    private PaymentMethod method;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "estado", nullable = false, length = 32)
    private PaymentStatus status;
    /** Fecha del registro; al confirmarse un pago de la pasarela pasa a ser la fecha de confirmacion. */
    @Column(name = "fecha")
    private LocalDateTime paidAt;
    @Column(name = "stripe_session_id", unique = true, updatable = false, length = 255)
    private String stripeSessionId;
    @Column(name = "stripe_payment_intent_id", unique = true, length = 255)
    private String stripePaymentIntentId;

    protected PaymentEntity() { }

    /** Pago inmediato (monedero o recarga simulada): nace COMPLETADO. */
    public PaymentEntity(Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                         LocalDateTime paidAt) {
        this(userId, membershipId, amount, Payment.DEFAULT_CURRENCY, method, PaymentStatus.COMPLETADO, paidAt, null);
    }

    private PaymentEntity(Integer userId, Integer membershipId, BigDecimal amount, String currency,
                          PaymentMethod method, PaymentStatus status, LocalDateTime paidAt, String stripeSessionId) {
        this.userId = userId;
        this.membershipId = membershipId;
        this.amount = amount;
        this.currency = currency;
        this.method = method;
        this.status = status;
        this.paidAt = paidAt;
        this.stripeSessionId = stripeSessionId;
    }

    /** Pago iniciado en la pasarela, a la espera de su webhook. */
    static PaymentEntity pending(Integer userId, Integer membershipId, BigDecimal amount, String currency,
                                 PaymentMethod method, LocalDateTime createdAt, String stripeSessionId) {
        return new PaymentEntity(userId, membershipId, amount, currency, method, PaymentStatus.PENDIENTE, createdAt,
                stripeSessionId);
    }

    void complete(String paymentIntentId, LocalDateTime confirmedAt) {
        requirePending();
        this.status = PaymentStatus.COMPLETADO;
        this.stripePaymentIntentId = paymentIntentId;
        this.paidAt = confirmedAt;
    }

    void fail() {
        requirePending();
        this.status = PaymentStatus.FALLIDO;
    }

    private void requirePending() {
        if (status != PaymentStatus.PENDIENTE) {
            throw new IllegalStateException("El PAGO " + id + " ya no esta PENDIENTE (" + status + ").");
        }
    }

    public Integer getId() { return id; }
    public Integer getUserId() { return userId; }
    public Integer getMembershipId() { return membershipId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentMethod getMethod() { return method; }
    public PaymentStatus getStatus() { return status; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public String getStripeSessionId() { return stripeSessionId; }
    public String getStripePaymentIntentId() { return stripePaymentIntentId; }
}
