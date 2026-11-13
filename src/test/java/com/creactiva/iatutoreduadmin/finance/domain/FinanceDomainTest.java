package com.creactiva.iatutoreduadmin.finance.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FinanceDomainTest {
    private final Wallet wallet = new Wallet(1, 7, new BigDecimal("100.00"));

    @Test
    void creditAndDebitReturnNewBalances() {
        assertThat(wallet.credit(new BigDecimal("25.50")).balance()).isEqualByComparingTo("125.50");
        assertThat(wallet.debit(new BigDecimal("100")).balance()).isEqualByComparingTo("0.00");
        assertThat(wallet.balance()).isEqualByComparingTo("100.00");
    }

    @Test
    void balanceCannotBecomeNegative() {
        assertThat(wallet.canDebit(new BigDecimal("100.01"))).isFalse();
        assertThatThrownBy(() -> wallet.debit(new BigDecimal("100.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void balanceCannotExceedColumnCapacity() {
        Wallet full = new Wallet(1, 7, Wallet.MAX_BALANCE);
        assertThat(full.canCredit(new BigDecimal("0.01"))).isFalse();
    }

    @Test
    void amountsMustBePositiveWithTwoDecimalsAtMost() {
        assertThat(Wallet.isValidAmount(new BigDecimal("0.01"))).isTrue();
        assertThat(Wallet.isValidAmount(new BigDecimal("10.500"))).isTrue();
        assertThat(Wallet.isValidAmount(BigDecimal.ZERO)).isFalse();
        assertThat(Wallet.isValidAmount(new BigDecimal("-1"))).isFalse();
        assertThat(Wallet.isValidAmount(new BigDecimal("1.001"))).isFalse();
        assertThat(Wallet.isValidAmount(null)).isFalse();
    }

    @Test
    void subscriptionIsActiveDuringMembershipDuration() {
        LocalDateTime paidAt = LocalDateTime.of(2026, 11, 1, 10, 0);
        Membership membership = new Membership(3, "Plata", new BigDecimal("500.00"), 30);
        Subscription subscription = Subscription.from(
                new Payment(9, 100, 3, new BigDecimal("500.00"), PaymentMethod.MONEDERO, paidAt), membership);

        assertThat(subscription.expiresAt()).isEqualTo(paidAt.plusDays(30));
        assertThat(subscription.isActiveAt(paidAt)).isTrue();
        assertThat(subscription.isActiveAt(paidAt.plusDays(30).minusSeconds(1))).isTrue();
        assertThat(subscription.isActiveAt(paidAt.plusDays(30))).isFalse();
        assertThat(subscription.isActiveAt(paidAt.minusSeconds(1))).isFalse();
    }
}
