package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "MONEDERO")
public class WalletEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_monedero")
    private Integer id;
    @Column(name = "id_estudiante", nullable = false, unique = true, updatable = false)
    private Integer studentId;
    @Column(name = "saldo_actual", nullable = false, precision = 10, scale = 2)
    private BigDecimal balance;

    protected WalletEntity() { }
    public WalletEntity(Integer studentId) {
        this.studentId = studentId;
        this.balance = BigDecimal.ZERO.setScale(2);
    }
    public Integer getId() { return id; }
    public Integer getStudentId() { return studentId; }
    public BigDecimal getBalance() { return balance; }
    /** Solo el adaptador lo invoca, siempre junto con el movimiento que justifica el cambio. */
    void setBalance(BigDecimal balance) { this.balance = balance; }
}
