package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "MEMBRESIA")
public class MembershipEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_membresia")
    private Integer id;
    @Column(name = "nombre", nullable = false, length = 80)
    private String name;
    @Column(name = "precio", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;
    @Column(name = "duracion_dias", nullable = false)
    private Integer durationDays;

    protected MembershipEntity() { }
    public MembershipEntity(Integer id, String name, BigDecimal price, Integer durationDays) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.durationDays = durationDays;
    }
    public Integer getId() { return id; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public Integer getDurationDays() { return durationDays; }
}
