package com.hutka.backend.adminapi.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Текущая запись очереди. Дата относится к просрочке, неудачной попытке возврата или открытию спора. */
public record DashboardAttentionItem(UUID id, UUID bookingId, UUID disputeId, Instant at, BigDecimal amount,
                                     String currency, boolean simulated, String subject) {
    public enum Kind { overdue_trip, failed_refund, open_dispute, trip_issue }
}
