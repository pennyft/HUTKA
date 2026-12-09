package com.hutka.backend.payments.service;

import com.hutka.backend.payments.AdjustmentScheduledEvent;
import com.hutka.backend.payments.Payment;
import com.hutka.backend.payments.PaymentRepository;
import com.hutka.backend.payments.PaymentRules;
import com.hutka.backend.payments.enums.PaymentKind;
import com.hutka.backend.payments.enums.PaymentStatus;
import com.hutka.backend.payments.gateway.PaymentGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Деньги по решению администратора (16.6): списание признанного ущерба с арендатора и возврат арендатору.
 *
 * schedule* — создают запись pending В ТРАНЗАКЦИИ ВЫЗЫВАЮЩЕГО (решение по спору и платёж фиксируются вместе) и публикуют
 * событие; execute — одна попытка исполнения через шлюз ВНЕ транзакции (по образцу PaymentService.charge). Ключ
 * идемпотентности для шлюза — id платежа, поэтому повтор не спишет и не вернёт деньги дважды.
 *
 * Решения (в стиле PAYMENTS_DECISIONS.md):
 *  - комиссия с ущерба — app.payments.damage-commission-percent (по умолчанию 0: ущерб идёт партнёру целиком, как
 *    просроченные часы); процент записывается в платёж снимком;
 *  - возврат ограничен суммой исходного списания. Комиссия и баланс партнёра уменьшаются пропорционально
 *    исходному распределению; один возврат на бронь (UNIQUE (booking_id, kind)).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdjustmentPaymentService {

    public enum Outcome { SUCCEEDED, FAILED, SKIPPED }

    private final PaymentRepository payments;
    private final AdjustmentTx adjustmentTx;
    private final PaymentTx paymentTx;
    private final PaymentGateway gateway;
    private final ApplicationEventPublisher events;

    @Value("${app.payments.currency:BYN}")
    private String currency;
    @Value("${app.payments.damage-commission-percent:0}")
    private BigDecimal damageCommissionPercent;

    // ---------------------------------------------------------------- создание (в транзакции вызывающего)

    @Transactional
    public Payment scheduleDamage(UUID bookingId, UUID partnerId, UUID renterId, BigDecimal damage) {
        if (payments.findByBookingIdAndKind(bookingId, PaymentKind.damage_charge).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ущерб по этой брони уже выставлен");
        }
        PaymentRules.Split split;
        try {
            split = PaymentRules.damageSplit(damage, damageCommissionPercent);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return save(Payment.builder()
                .bookingId(bookingId).partnerId(partnerId).renterId(renterId)
                .kind(PaymentKind.damage_charge)
                .commissionPercent(damageCommissionPercent), split, currency);
    }

    /** Возврат арендатору; требует успешного списания за поездку (иначе возвращать нечего). */
    @Transactional
    public Payment scheduleRefund(UUID bookingId, BigDecimal refund) {
        Payment charge = payments.findByBookingIdAndKind(bookingId, PaymentKind.trip_charge)
                .filter(p -> p.getStatus() == PaymentStatus.succeeded)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Поездка ещё не оплачена арендатором: возвращать нечего. Вернитесь к возврату после списания"));
        if (payments.findByBookingIdAndKind(bookingId, PaymentKind.refund).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Возврат по этой брони уже оформлен");
        }
        if (!gateway.providerName().equals(charge.getProvider())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Для возврата нужен провайдер исходного списания");
        }
        PaymentRules.Split split;
        try {
            split = PaymentRules.refundSplit(refund, charge.getAmount(), charge.getCommissionAmount());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return save(Payment.builder()
                .bookingId(bookingId).partnerId(charge.getPartnerId()).renterId(charge.getRenterId())
                .kind(PaymentKind.refund)
                .commissionPercent(charge.getCommissionPercent()), split, charge.getCurrency());
    }

    private Payment save(Payment.PaymentBuilder builder, PaymentRules.Split split, String operationCurrency) {
        Payment saved;
        try {
            saved = payments.saveAndFlush(builder
                    .status(PaymentStatus.pending)
                    .amount(split.amount())
                    .commissionAmount(split.commission())
                    .partnerAmount(split.partnerAmount())
                    .currency(operationCurrency)
                    .provider(gateway.providerName())
                    .attempts(0)
                    .build());
        } catch (DataIntegrityViolationException e) {
            // гонка двух одинаковых запросов: сработал UNIQUE (booking_id, kind)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Такая операция по этой брони уже оформлена");
        }
        events.publishEvent(new AdjustmentScheduledEvent(saved.getId()));
        return saved;
    }

    // ---------------------------------------------------------------- исполнение (вне транзакции)

    /** Одна попытка: списать ущерб или вернуть деньги. Уже успешный платёж и trip_charge пропускаются. */
    public Outcome execute(UUID paymentId) {
        AdjustmentTx.Started s = adjustmentTx.begin(paymentId, gateway.providerName());
        if (s == null) {
            return Outcome.SKIPPED;
        }
        PaymentGateway.GatewayResult result;
        try {
            if (s.kind() == PaymentKind.refund) {
                result = gateway.refund(new PaymentGateway.RefundRequest(s.paymentId(), s.bookingId(), s.renterId(),
                        s.amount().abs(), s.currency(), "HUTKA: возврат по спору, бронь " + s.bookingId(), s.originalProviderRef()));
            } else {
                result = gateway.charge(new PaymentGateway.ChargeRequest(s.paymentId(), s.bookingId(), s.renterId(),
                        s.amount(), s.currency(), "HUTKA: возмещение ущерба по спору, бронь " + s.bookingId()));
            }
        } catch (PaymentGateway.PaymentGatewayException e) {
            result = PaymentGateway.GatewayResult.failure(e.getMessage());
        }
        paymentTx.finish(paymentId, result);
        if (result.success()) {
            log.info("Платёж по спору {} ({}): {} {} ({})", paymentId, s.kind(), s.amount(), s.currency(), gateway.providerName());
            return Outcome.SUCCEEDED;
        }
        log.warn("Платёж по спору {} ({}): неудача — {}", paymentId, s.kind(), result.failureReason());
        return Outcome.FAILED;
    }
}
