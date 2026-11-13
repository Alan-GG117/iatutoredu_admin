package com.creactiva.iatutoreduadmin.finance.domain;

import java.math.BigDecimal;

/** Tipo de membresia del catalogo (tabla MEMBRESIA). La vigencia de una compra es {@code durationDays}. */
public record Membership(Integer id, String name, BigDecimal price, int durationDays) {
}
