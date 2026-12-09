package com.hutka.backend.payments.service;

import com.hutka.backend.payments.Payment;
import com.hutka.backend.payments.PaymentRepository;
import com.hutka.backend.payments.enums.PaymentKind;
import com.hutka.backend.payments.enums.PaymentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Короткая транзакция начала попытки для damage_charge и refund (параллель PaymentTx.begin для trip_charge).
 * Результат шлюза записывает уже существующий PaymentTx.finish. Вызов шлюза между ними идёт вне транзакции.
 */
@Service
@RequiredArgsConstructor
public class AdjustmentTx {

    /** amount здесь — со знаком, как в БД (у возврата отрицательная); originalProviderRef — только для refund. */
    public record Started(UUID paymentId, UUID bookingId, UUID renterId, PaymentKind kind, BigDecimal amount,
                          String currency, String originalProviderRef) {}

    private final PaymentRepository payments;

    /** null — платежа нет, это trip_charge (у него свой путь) или он уже успешен: повторять нельзя. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Started begin(UUID paymentId, String provider) {
        Payment p = payments.findById(paymentId).orElse(null);
        if (p == null || p.getKind() == PaymentKind.trip_charge || p.getStatus() == PaymentStatus.succeeded) {
            return null;
        }
        String originalRef = null;
        if (p.getKind() == PaymentKind.refund) {
            Payment charge = payments.findByBookingIdAndKind(p.getBookingId(), PaymentKind.trip_charge)
                    .filter(original -> original.getStatus() == PaymentStatus.succeeded && provider.equals(original.getProvider()))
                    .orElse(null);
            if (charge == null) {
                return null;
            }
            originalRef = charge.getProviderRef();
        }
        p.setStatus(PaymentStatus.pending);
        p.setAttempts(p.getAttempts() + 1);
        p.setProvider(provider);
        p.setUpdatedAt(Instant.now());
        return new Started(p.getId(), p.getBookingId(), p.getRenterId(), p.getKind(), p.getAmount(), p.getCurrency(), originalRef);
    }
}
