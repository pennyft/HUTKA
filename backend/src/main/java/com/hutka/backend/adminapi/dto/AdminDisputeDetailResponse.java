package com.hutka.backend.adminapi.dto;

import com.hutka.backend.adminapi.AdminActionType;
import com.hutka.backend.booking.enums.BookingStatus;
import com.hutka.backend.car.enums.CarStatus;
import com.hutka.backend.disputes.enums.DisputeDecision;
import com.hutka.backend.disputes.enums.DisputeStatus;
import com.hutka.backend.payments.enums.PaymentKind;
import com.hutka.backend.payments.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Карточка спора для решения (16.6): стороны, машина, бронь с фото до/после и временная шкала.
 * Переписки (тикеты поддержки) здесь пока нет — пакета support ещё нет, см. docs/DISPUTES_DECISIONS.md.
 */
public record AdminDisputeDetailResponse(
        UUID id,
        DisputeStatus status,
        DisputeDecision decision,
        BigDecimal damageAmount,
        Instant createdAt,
        Instant resolvedAt,
        UUID resolvedByAdminId,
        Party renter,
        Party partner,
        CarInfo car,
        BookingInfo booking,
        List<TimelineEvent> timeline,
        List<PaymentItem> payments,
        boolean paymentSimulationEnabled,
        List<ActionItem> actions) {

    /** blocked — сторона уже заблокирована администратором (кнопку блокировки показывать не нужно). */
    public record Party(UUID id, String name, String email, String phone, boolean blocked) {}

    public record CarInfo(UUID id, String make, String model, String plateNumber, CarStatus status) {}

    public record BookingInfo(
            UUID id,
            BookingStatus status,
            Instant plannedStartAt,
            Instant plannedEndAt,
            Instant actualStartAt,
            Instant actualEndAt,
            Instant escalatedAt,
            List<String> photosBefore,
            List<String> photosAfter,
            BigDecimal pricePerHour,
            BigDecimal priceEstimate,
            BigDecimal finalPrice,
            BigDecimal discountAmount,
            BigDecimal overdueHours,
            String declineReason) {}

    /**
     * Деньги по брони: списание за поездку, ущерб, возврат. amount со знаком (возврат отрицательный).
     * status failed при attempts >= app.payments.max-attempts означает «нужен ручной разбор» (кнопка повтора).
     */
    public record PaymentItem(UUID id, PaymentKind kind, PaymentStatus status, BigDecimal amount, String currency,
                              int attempts, String failureReason, Instant createdAt, Instant updatedAt, boolean simulated) {}

    /**
     * Журнал действий администраторов по этому спору, новые первыми. action: dispute_resolved (details — решение,
     * amount — ущерб), dispute_refund (amount — возврат), payments_retry (details — виды повторённых платежей),
     * user_blocked (targetUserId — кого заблокировали, details — причина). adminName может быть null, если запись админа удалена.
     */
    public record ActionItem(UUID id, AdminActionType action, UUID adminId, String adminName, UUID targetUserId,
                             BigDecimal amount, String details, Instant createdAt) {}

    /** event: booking_created, booking_confirmed, trip_started, dispute_opened, trip_finished, dispute_resolved. */
    public record TimelineEvent(String event, Instant at) {}
}
