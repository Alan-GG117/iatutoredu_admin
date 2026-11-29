package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Registro de MOVIMIENTO_MONEDERO. Sin setters y con columnas no actualizables: es inalterable. */
@Entity
@Table(name = "MOVIMIENTO_MONEDERO")
public class WalletMovementEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_movimiento")
    private Integer id;
    @Column(name = "id_monedero", nullable = false, updatable = false)
    private Integer walletId;
    @Enumerated(EnumType.STRING) @Column(name = "tipo_movimiento", nullable = false, updatable = false)
    private MovementType type;
    @Column(name = "monto", nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(name = "fecha", updatable = false)
    private LocalDateTime createdAt;
    /** PAGO que origino el movimiento (abonos confirmados por Stripe); unico: un pago abona a lo mas una vez. */
    @Column(name = "id_pago", unique = true, updatable = false)
    private Integer paymentId;

    protected WalletMovementEntity() { }
    public WalletMovementEntity(Integer walletId, MovementType type, BigDecimal amount, LocalDateTime createdAt) {
        this(walletId, type, amount, createdAt, null);
    }
    public WalletMovementEntity(Integer walletId, MovementType type, BigDecimal amount, LocalDateTime createdAt,
                                Integer paymentId) {
        this.walletId = walletId;
        this.type = type;
        this.amount = amount;
        this.createdAt = createdAt;
        this.paymentId = paymentId;
    }
    public Integer getId() { return id; }
    public Integer getWalletId() { return walletId; }
    public MovementType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Integer getPaymentId() { return paymentId; }
}
