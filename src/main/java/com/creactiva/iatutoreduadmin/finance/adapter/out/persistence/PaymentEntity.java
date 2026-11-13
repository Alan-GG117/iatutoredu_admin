package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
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

/** Registro de PAGO. Sin setters: un pago no se modifica una vez registrado. */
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
    /** VARCHAR(50) en el esquema; se fija el tipo para que Hibernate no espere un ENUM nativo de MySQL. */
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "metodo_pago", nullable = false, updatable = false, length = 50)
    private PaymentMethod method;
    @Column(name = "fecha", updatable = false)
    private LocalDateTime paidAt;

    protected PaymentEntity() { }
    public PaymentEntity(Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                         LocalDateTime paidAt) {
        this.userId = userId;
        this.membershipId = membershipId;
        this.amount = amount;
        this.method = method;
        this.paidAt = paidAt;
    }
    public Integer getId() { return id; }
    public Integer getUserId() { return userId; }
    public Integer getMembershipId() { return membershipId; }
    public BigDecimal getAmount() { return amount; }
    public PaymentMethod getMethod() { return method; }
    public LocalDateTime getPaidAt() { return paidAt; }
}
