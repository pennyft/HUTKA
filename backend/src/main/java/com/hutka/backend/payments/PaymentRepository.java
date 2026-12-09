package com.hutka.backend.payments;

import com.hutka.backend.payments.enums.PaymentKind;
import com.hutka.backend.payments.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /** Агрегат по успешным платежам за период — для админских «Финансов» (16.5). */
    interface Totals {
        BigDecimal getGrossCharged();

        BigDecimal getRefunded();

        BigDecimal getCommission();

        BigDecimal getPartnerAmount();

        long getPaymentsCount();
    }

    Optional<Payment> findByBookingIdAndKind(UUID bookingId, PaymentKind kind);

    /** Какие из переданных броней уже имеют платёж (sweeper ищет завершённые брони без платежа). */
    @Query("select p.bookingId from Payment p where p.bookingId in :ids")
    List<UUID> findBookingIdsIn(@Param("ids") Collection<UUID> ids);

    /** Брони, у которых уже есть платёж ЗА ПОЕЗДКУ (kind = trip_charge): платежи по спору не должны скрывать отсутствие списания. */
    @Query("select p.bookingId from Payment p where p.bookingId in :ids and p.kind = :kind")
    List<UUID> findChargedBookingIds(@Param("ids") Collection<UUID> ids, @Param("kind") PaymentKind kind);

    /** Все платежи брони (карточка спора: списание за поездку, ущерб, возврат). */
    List<Payment> findByBookingIdOrderByCreatedAt(UUID bookingId);

    /** Кандидаты на повтор: неудачные и «зависшие» pending; точное время повтора проверяет PaymentRules.retryDue. */
    List<Payment> findByStatusInAndAttemptsLessThanAndUpdatedAtBefore(Collection<PaymentStatus> statuses, int maxAttempts,
                                                                      Instant before, Pageable pageable);

    // ---------------------------------------------------------------- выплаты

    /** Партнёры, у которых есть успешные платежи, ещё не включённые в выплату. */
    @Query("select distinct p.partnerId from Payment p "
            + "where p.status = :status and p.provider = :provider and p.payoutId is null and p.createdAt < :before")
    List<UUID> findPartnersWithUnpaid(@Param("status") PaymentStatus status, @Param("provider") String provider,
                                      @Param("before") Instant before);

    @Query("select p from Payment p where p.partnerId = :partnerId and p.status = :status and p.provider = :provider "
            + "and p.payoutId is null and p.createdAt < :before order by p.createdAt")
    List<Payment> findUnpaid(@Param("partnerId") UUID partnerId, @Param("status") PaymentStatus status,
                             @Param("provider") String provider, @Param("before") Instant before);

    /**
     * Включает платежи в выплату одним UPDATE; платёж, уже попавший в другую выплату, не затрагивается — по числу
     * обновлённых строк вызывающий замечает гонку и откатывает транзакцию.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Payment p set p.payoutId = :payoutId, p.updatedAt = :now where p.id in :ids and p.payoutId is null")
    int attachToPayout(@Param("ids") Collection<UUID> ids, @Param("payoutId") UUID payoutId, @Param("now") Instant now);

    List<Payment> findByPayoutIdOrderByCreatedAt(UUID payoutId);

    /** Баланс партнёра «до следующей выплаты» (10.6): начислено, но ещё не включено ни в одну выплату. */
    @Query("select coalesce(sum(p.partnerAmount), 0) from Payment p "
            + "where p.partnerId = :partnerId and p.status = :status and p.payoutId is null")
    BigDecimal accruedBalance(@Param("partnerId") UUID partnerId, @Param("status") PaymentStatus status);

    /** То же по всем партнёрам. */
    @Query("select coalesce(sum(p.partnerAmount), 0) from Payment p where p.status = :status and p.payoutId is null")
    BigDecimal accruedBalanceAll(@Param("status") PaymentStatus status);

    boolean existsByProviderAndStatusAndPayoutIdIsNull(String provider, PaymentStatus status);

    boolean existsByPartnerIdAndProviderAndStatusAndPayoutIdIsNull(UUID partnerId, String provider, PaymentStatus status);

    // ---------------------------------------------------------------- отчёты (16.5)

    @Query("select coalesce(sum(case when p.amount > 0 then p.amount else 0 end), 0) as grossCharged, "
            + "coalesce(sum(case when p.amount < 0 then -p.amount else 0 end), 0) as refunded, "
            + "coalesce(sum(p.commissionAmount), 0) as commission, coalesce(sum(p.partnerAmount), 0) as partnerAmount, "
            + "coalesce(sum(case when p.amount > 0 then 1L else 0L end), 0L) as paymentsCount "
            + "from Payment p where p.status = :status and p.createdAt >= :from and p.createdAt < :to")
    Totals totals(@Param("status") PaymentStatus status, @Param("from") Instant from, @Param("to") Instant to);

    Page<Payment> findByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            PaymentStatus status, Instant from, Instant to, Pageable pageable);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(PaymentStatus status, Instant from, Instant to);

    long countByStatusAndKindNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            PaymentStatus status, PaymentKind excluded, Instant from, Instant to);

    boolean existsByProviderAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(String provider, Instant from, Instant to);
}
