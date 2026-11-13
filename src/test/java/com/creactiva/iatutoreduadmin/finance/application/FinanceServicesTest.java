package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.application.port.out.FinanceStudentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceServicesTest {
    private static final int STUDENT_ID = 7;
    private static final int STUDENT_USER_ID = 100;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-12T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private final CurrentUser student = user(STUDENT_USER_ID, CurrentUser.STUDENT);
    private final CurrentUser otherStudent = user(200, CurrentUser.STUDENT);
    private final CurrentUser advisor = user(300, CurrentUser.ADVISOR);
    private final CurrentUser admin = user(400, CurrentUser.ADMIN);
    private final Membership plata = new Membership(3, "Plata", new BigDecimal("500.00"), 30);

    @Mock FinanceStudentPort students;
    @Mock WalletPort wallets;
    @Mock PaymentPort payments;
    @Mock MembershipPort memberships;

    private WalletService walletService;
    private SubscriptionService subscriptionService;
    private MembershipService membershipService;

    @BeforeEach
    void setUp() {
        FinanceAccessPolicy access = new FinanceAccessPolicy(students);
        walletService = new WalletService(wallets, payments, access, CLOCK);
        subscriptionService = new SubscriptionService(memberships, payments, students, walletService, access, CLOCK);
        membershipService = new MembershipService(memberships, access);
        lenient().when(students.findUserIdByStudentId(STUDENT_ID)).thenReturn(Optional.of(STUDENT_USER_ID));
        lenient().when(students.findStudentIdByUserId(STUDENT_USER_ID)).thenReturn(Optional.of(STUDENT_ID));
    }

    // --- Monedero ---

    @Test
    void topUpRecordsSimulatedPaymentAndCreditMovement() {
        when(wallets.lockWallet(STUDENT_ID)).thenReturn(wallet("10.00"));

        WalletStatement statement = walletService.topUp(student, new BigDecimal("40.00"));

        assertThat(statement.wallet().balance()).isEqualByComparingTo("50.00");
        verify(payments).record(STUDENT_USER_ID, null, new BigDecimal("40.00"), PaymentMethod.TARJETA_SIMULADA, NOW);
        verify(wallets).applyMovement(wallet("50.00"), MovementType.ABONO, new BigDecimal("40.00"), NOW);
    }

    @Test
    void onlyStudentsCanTopUp() {
        assertStatus(() -> walletService.topUp(admin, new BigDecimal("10")), HttpStatus.FORBIDDEN);
        verify(wallets, never()).lockWallet(any());
    }

    @Test
    void topUpRejectsInvalidAmountsAndOverflow() {
        assertStatus(() -> walletService.topUp(student, new BigDecimal("0")), HttpStatus.BAD_REQUEST);
        when(wallets.lockWallet(STUDENT_ID)).thenReturn(new Wallet(1, STUDENT_ID, Wallet.MAX_BALANCE));
        assertStatus(() -> walletService.topUp(student, new BigDecimal("1")), HttpStatus.CONFLICT);
        verify(payments, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void chargeWithInsufficientBalanceIsRejected() {
        when(wallets.lockWallet(STUDENT_ID)).thenReturn(wallet("5.00"));

        assertStatus(() -> walletService.charge(STUDENT_ID, new BigDecimal("5.01")), HttpStatus.CONFLICT);
        verify(wallets, never()).applyMovement(any(), any(), any(), any());
    }

    @Test
    void walletIsReadableByOwnerAndStaffOnly() {
        when(wallets.ensureWallet(STUDENT_ID)).thenReturn(wallet("0.00"));
        when(wallets.findMovements(1)).thenReturn(List.of());

        assertThat(walletService.wallet(student, STUDENT_ID).wallet().studentId()).isEqualTo(STUDENT_ID);
        assertThat(walletService.wallet(advisor, STUDENT_ID).wallet().studentId()).isEqualTo(STUDENT_ID);
        assertStatus(() -> walletService.wallet(otherStudent, STUDENT_ID), HttpStatus.FORBIDDEN);
    }

    @Test
    void staffGetsNotFoundForUnknownStudent() {
        when(students.findUserIdByStudentId(99)).thenReturn(Optional.empty());
        assertStatus(() -> walletService.wallet(admin, 99), HttpStatus.NOT_FOUND);
    }

    // --- Suscripciones ---

    @Test
    void purchaseChargesWalletAndRecordsMembershipPayment() {
        when(memberships.findById(3)).thenReturn(Optional.of(plata));
        when(wallets.lockWallet(STUDENT_ID)).thenReturn(wallet("600.00"));
        when(payments.record(eq(STUDENT_USER_ID), eq(3), any(), eq(PaymentMethod.MONEDERO), eq(NOW)))
                .thenReturn(new Payment(9, STUDENT_USER_ID, 3, plata.price(), PaymentMethod.MONEDERO, NOW));

        SubscriptionStatus status = subscriptionService.purchase(student, STUDENT_ID, 3);

        assertThat(status.active()).isTrue();
        assertThat(status.subscription().expiresAt()).isEqualTo(NOW.plusDays(30));
        verify(wallets).applyMovement(wallet("100.00"), MovementType.CARGO, plata.price(), NOW);
    }

    @Test
    void purchaseWithoutEnoughBalanceDoesNotRecordPayment() {
        when(memberships.findById(3)).thenReturn(Optional.of(plata));
        when(wallets.lockWallet(STUDENT_ID)).thenReturn(wallet("499.99"));

        assertStatus(() -> subscriptionService.purchase(student, STUDENT_ID, 3), HttpStatus.CONFLICT);
        verify(payments, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void onlyTheOwnerCanPurchase() {
        assertStatus(() -> subscriptionService.purchase(admin, STUDENT_ID, 3), HttpStatus.FORBIDDEN);
        assertStatus(() -> subscriptionService.purchase(otherStudent, STUDENT_ID, 3), HttpStatus.FORBIDDEN);
    }

    @Test
    void expiredSubscriptionIsReportedAsInactive() {
        Payment old = new Payment(9, STUDENT_USER_ID, 3, plata.price(), PaymentMethod.MONEDERO, NOW.minusDays(31));
        when(payments.findLatestMembershipPayment(STUDENT_USER_ID)).thenReturn(Optional.of(old));
        when(memberships.findById(3)).thenReturn(Optional.of(plata));

        SubscriptionStatus status = subscriptionService.current(student, STUDENT_ID);

        assertThat(status.subscription()).isNotNull();
        assertThat(status.active()).isFalse();
        assertThat(subscriptionService.activeSubscription(STUDENT_ID)).isEmpty();
    }

    @Test
    void studentWithoutPurchasesHasNoSubscription() {
        when(payments.findLatestMembershipPayment(STUDENT_USER_ID)).thenReturn(Optional.empty());

        SubscriptionStatus status = subscriptionService.current(advisor, STUDENT_ID);

        assertThat(status.subscription()).isNull();
        assertThat(status.active()).isFalse();
    }

    // --- Catalogo ---

    @Test
    void onlyAdminManagesCatalog() {
        assertStatus(() -> membershipService.create(advisor, "Oro", new BigDecimal("900"), 180),
                HttpStatus.FORBIDDEN);
        when(memberships.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(membershipService.create(admin, "  Oro ", new BigDecimal("900"), 180).name()).isEqualTo("Oro");
    }

    @Test
    void purchasedMembershipCannotBeDeletedOrChangeDuration() {
        when(memberships.findById(3)).thenReturn(Optional.of(plata));
        when(memberships.hasPayments(3)).thenReturn(true);

        assertStatus(() -> membershipService.delete(admin, 3), HttpStatus.CONFLICT);
        assertStatus(() -> membershipService.update(admin, 3, "Plata", plata.price(), 60), HttpStatus.CONFLICT);
        when(memberships.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(membershipService.update(admin, 3, "Plata", new BigDecimal("550.00"), 30).price())
                .isEqualByComparingTo("550.00");
        verify(memberships, never()).deleteById(any());
    }

    private static Wallet wallet(String balance) {
        return new Wallet(1, STUDENT_ID, new BigDecimal(balance));
    }

    private static CurrentUser user(int userId, String role) {
        return new CurrentUser(userId, Set.of(role));
    }

    private static void assertStatus(ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(status);
    }
}
