package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public final class FinanceRequests {
    private static final String MAX_AMOUNT = "99999999.99";

    private FinanceRequests() { }

    public record MembershipRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull @DecimalMin("0.01") @DecimalMax(MAX_AMOUNT) @Digits(integer = 8, fraction = 2) BigDecimal price,
            @NotNull @Positive Integer durationDays) { }

    public record SubscriptionRequest(@NotNull Integer membershipId) { }

    /** Recarga con Stripe: solo el monto a abonar; el backend lo valida (minimo 10.00 MXN, maximo del monedero). */
    public record WalletCheckoutRequest(
            @NotNull @DecimalMin("0.01") @DecimalMax(MAX_AMOUNT) @Digits(integer = 8, fraction = 2) BigDecimal amount) { }

    /** Compra de membresia con Stripe: el precio se toma de MEMBRESIA, nunca del cliente. */
    public record MembershipCheckoutRequest(@NotNull Integer membershipId) { }
}
