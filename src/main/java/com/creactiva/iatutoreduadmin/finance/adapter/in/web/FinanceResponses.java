package com.creactiva.iatutoreduadmin.finance.adapter.in.web;

import com.creactiva.iatutoreduadmin.finance.application.SubscriptionStatus;
import com.creactiva.iatutoreduadmin.finance.application.WebhookOutcome;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentGatewayPort.CheckoutSession;
import com.creactiva.iatutoreduadmin.finance.application.WalletStatement;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentStatus;
import com.creactiva.iatutoreduadmin.finance.domain.Subscription;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class FinanceResponses {
    private FinanceResponses() { }

    public record MembershipResponse(Integer id, String name, BigDecimal price, int durationDays) {
        static MembershipResponse from(Membership membership) {
            return new MembershipResponse(membership.id(), membership.name(), membership.price(),
                    membership.durationDays());
        }
    }

    public record MovementResponse(Integer id, MovementType type, BigDecimal amount, LocalDateTime createdAt) {
        static MovementResponse from(WalletMovement movement) {
            return new MovementResponse(movement.id(), movement.type(), movement.amount(), movement.createdAt());
        }
    }

    public record WalletResponse(Integer walletId, Integer studentId, BigDecimal balance,
                                 List<MovementResponse> movements) {
        static WalletResponse from(WalletStatement statement) {
            return new WalletResponse(statement.wallet().id(), statement.wallet().studentId(),
                    statement.wallet().balance(), statement.movements().stream().map(MovementResponse::from).toList());
        }
    }

    public record SubscriptionResponse(Integer studentId, boolean active, MembershipResponse membership,
                                       Integer paymentId, LocalDateTime startedAt, LocalDateTime expiresAt) {
        static SubscriptionResponse from(SubscriptionStatus status) {
            Subscription subscription = status.subscription();
            if (subscription == null) {
                return new SubscriptionResponse(status.studentId(), false, null, null, null, null);
            }
            return new SubscriptionResponse(status.studentId(), status.active(),
                    MembershipResponse.from(subscription.membership()), subscription.paymentId(),
                    subscription.startedAt(), subscription.expiresAt());
        }
    }

    public record PaymentResponse(Integer id, Integer membershipId, BigDecimal amount, PaymentMethod method,
                                  LocalDateTime paidAt, PaymentStatus status, String currency) {
        static PaymentResponse from(Payment payment) {
            return new PaymentResponse(payment.id(), payment.membershipId(), payment.amount(), payment.method(),
                    payment.paidAt(), payment.status(), payment.currency());
        }
    }

    /** El frontend redirige a {@code checkoutUrl}; {@code sessionId} vuelve en la success_url. */
    public record CheckoutResponse(String checkoutUrl, String sessionId) {
        static CheckoutResponse from(CheckoutSession session) {
            return new CheckoutResponse(session.checkoutUrl(), session.sessionId());
        }
    }

    public record WebhookResponse(boolean received, WebhookOutcome outcome) { }
}
