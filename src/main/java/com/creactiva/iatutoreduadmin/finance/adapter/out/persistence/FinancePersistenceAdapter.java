package com.creactiva.iatutoreduadmin.finance.adapter.out.persistence;

import com.creactiva.iatutoreduadmin.finance.application.port.out.FinanceStudentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.MembershipPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.PaymentPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.ProcessedGatewayEventPort;
import com.creactiva.iatutoreduadmin.finance.application.port.out.WalletPort;
import com.creactiva.iatutoreduadmin.finance.domain.Membership;
import com.creactiva.iatutoreduadmin.finance.domain.MovementType;
import com.creactiva.iatutoreduadmin.finance.domain.Payment;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentMethod;
import com.creactiva.iatutoreduadmin.finance.domain.PaymentStatus;
import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class FinancePersistenceAdapter implements FinanceStudentPort, MembershipPort, PaymentPort, WalletPort,
        ProcessedGatewayEventPort {
    private final EntityManager entityManager;
    private final MembershipJpaRepository memberships;
    private final PaymentJpaRepository payments;
    private final WalletJpaRepository wallets;
    private final WalletMovementJpaRepository movements;

    public FinancePersistenceAdapter(EntityManager entityManager, MembershipJpaRepository memberships,
                                     PaymentJpaRepository payments, WalletJpaRepository wallets,
                                     WalletMovementJpaRepository movements) {
        this.entityManager = entityManager;
        this.memberships = memberships;
        this.payments = payments;
        this.wallets = wallets;
        this.movements = movements;
    }

    // --- Estudiantes (consulta directa: finanzas no depende de las entidades de identity) ---

    @Override
    public Optional<Integer> findUserIdByStudentId(Integer studentId) {
        return scalar("SELECT id_usuario FROM ESTUDIANTE WHERE id_estudiante = :id", studentId);
    }

    @Override
    public Optional<Integer> findStudentIdByUserId(Integer userId) {
        return scalar("SELECT id_estudiante FROM ESTUDIANTE WHERE id_usuario = :id", userId);
    }

    // --- Membresias ---

    @Override
    public List<Membership> findAll() {
        return memberships.findAllByOrderByIdAsc().stream().map(this::toMembership).toList();
    }

    @Override
    public Optional<Membership> findById(Integer id) {
        return memberships.findById(id).map(this::toMembership);
    }

    @Override
    @Transactional
    public Membership save(Membership membership) {
        return toMembership(memberships.save(new MembershipEntity(membership.id(), membership.name(),
                membership.price(), membership.durationDays())));
    }

    @Override
    @Transactional
    public void deleteById(Integer id) {
        memberships.deleteById(id);
    }

    @Override
    public boolean hasPayments(Integer id) {
        return payments.existsByMembershipId(id);
    }

    // --- Pagos ---

    @Override
    @Transactional
    public Payment record(Integer userId, Integer membershipId, BigDecimal amount, PaymentMethod method,
                          LocalDateTime paidAt) {
        return toPayment(payments.save(new PaymentEntity(userId, membershipId, amount, method, paidAt)));
    }

    @Override
    public List<Payment> findByUserId(Integer userId) {
        return payments.findByUserIdOrderByPaidAtDescIdDesc(userId).stream().map(this::toPayment).toList();
    }

    @Override
    public Optional<Payment> findLatestMembershipPayment(Integer userId) {
        return payments.findFirstByUserIdAndMembershipIdIsNotNullAndStatusOrderByPaidAtDescIdDesc(userId,
                PaymentStatus.COMPLETADO).map(this::toPayment);
    }

    @Override
    @Transactional
    public Payment recordPending(Integer userId, Integer membershipId, BigDecimal amount, String currency,
                                 PaymentMethod method, LocalDateTime createdAt, String gatewaySessionId) {
        return toPayment(payments.saveAndFlush(PaymentEntity.pending(userId, membershipId, amount, currency, method,
                createdAt, gatewaySessionId)));
    }

    @Override
    @Transactional
    public Optional<Payment> lockByGatewaySessionId(String gatewaySessionId) {
        return payments.findForUpdateByStripeSessionId(gatewaySessionId).map(this::toPayment);
    }

    @Override
    @Transactional
    public Payment markCompleted(Integer paymentId, String gatewayPaymentId, LocalDateTime paidAt) {
        PaymentEntity entity = payment(paymentId);
        entity.complete(gatewayPaymentId, paidAt);
        return toPayment(payments.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public Payment markFailed(Integer paymentId) {
        PaymentEntity entity = payment(paymentId);
        entity.fail();
        return toPayment(payments.saveAndFlush(entity));
    }

    private PaymentEntity payment(Integer paymentId) {
        return payments.findById(paymentId)
                .orElseThrow(() -> new IllegalStateException("Pago inexistente: " + paymentId));
    }

    // --- Eventos de la pasarela ya procesados (EVENTO_PROCESADO, compartida con integracion) ---

    @Override
    public boolean exists(String eventId) {
        return !entityManager.createNativeQuery("SELECT 1 FROM EVENTO_PROCESADO WHERE id_evento = :id")
                .setParameter("id", eventId).getResultList().isEmpty();
    }

    @Override
    @Transactional
    public void record(String eventId, String type, String outcome, LocalDateTime receivedAt) {
        entityManager.createNativeQuery("INSERT INTO EVENTO_PROCESADO (id_evento, tipo, resultado, fecha_recepcion) "
                        + "VALUES (:id, :type, :outcome, :receivedAt)")
                .setParameter("id", eventId)
                .setParameter("type", type)
                .setParameter("outcome", outcome)
                .setParameter("receivedAt", receivedAt)
                .executeUpdate();
    }

    // --- Monedero ---

    @Override
    public Optional<Wallet> findByStudentId(Integer studentId) {
        return wallets.findByStudentId(studentId).map(this::toWallet);
    }

    @Override
    @Transactional
    public Wallet ensureWallet(Integer studentId) {
        return toWallet(wallets.findByStudentId(studentId)
                .orElseGet(() -> wallets.saveAndFlush(new WalletEntity(studentId))));
    }

    @Override
    @Transactional
    public Wallet lockWallet(Integer studentId) {
        Optional<WalletEntity> locked = wallets.findForUpdateByStudentId(studentId);
        if (locked.isPresent()) {
            return toWallet(locked.get());
        }
        // La fila recien insertada queda bloqueada por esta transaccion hasta su confirmacion.
        return toWallet(wallets.saveAndFlush(new WalletEntity(studentId)));
    }

    @Override
    @Transactional
    public WalletMovement applyMovement(Wallet updated, MovementType type, BigDecimal amount, LocalDateTime at) {
        return applyMovement(updated, type, amount, at, null);
    }

    @Override
    @Transactional
    public WalletMovement applyMovement(Wallet updated, MovementType type, BigDecimal amount, LocalDateTime at,
                                        Integer paymentId) {
        WalletEntity entity = wallets.findById(updated.id())
                .orElseThrow(() -> new IllegalStateException("Monedero inexistente: " + updated.id()));
        entity.setBalance(updated.balance());
        wallets.save(entity);
        return toMovement(movements.saveAndFlush(new WalletMovementEntity(updated.id(), type, amount, at, paymentId)));
    }

    @Override
    public List<WalletMovement> findMovements(Integer walletId) {
        return movements.findByWalletIdOrderByIdDesc(walletId).stream().map(this::toMovement).toList();
    }

    private Optional<Integer> scalar(String query, Integer id) {
        return entityManager.createNativeQuery(query).setParameter("id", id).getResultStream()
                .map(value -> ((Number) value).intValue()).findFirst();
    }

    private Membership toMembership(MembershipEntity entity) {
        return new Membership(entity.getId(), entity.getName(), entity.getPrice(), entity.getDurationDays());
    }

    private Payment toPayment(PaymentEntity entity) {
        return new Payment(entity.getId(), entity.getUserId(), entity.getMembershipId(), entity.getAmount(),
                entity.getMethod(), entity.getPaidAt(), entity.getStatus(), entity.getCurrency());
    }

    private Wallet toWallet(WalletEntity entity) {
        return new Wallet(entity.getId(), entity.getStudentId(), entity.getBalance());
    }

    private WalletMovement toMovement(WalletMovementEntity entity) {
        return new WalletMovement(entity.getId(), entity.getWalletId(), entity.getType(), entity.getAmount(),
                entity.getCreatedAt(), entity.getPaymentId());
    }
}
