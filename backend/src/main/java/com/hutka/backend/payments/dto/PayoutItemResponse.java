package com.hutka.backend.payments.dto;

import com.hutka.backend.payments.enums.PaymentKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Строка детализации выплаты: списание или возврат вместе с долями платформы и партнёра. */
public record PayoutItemResponse(UUID id, UUID bookingId, PaymentKind kind, BigDecimal amount, BigDecimal commission,
                                 BigDecimal partnerAmount, Instant chargedAt, boolean simulated) {}
