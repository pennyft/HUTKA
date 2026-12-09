package com.hutka.backend.adminapi.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** POST /admin/disputes/{id}/refund: сколько вернуть арендатору (правила суммы — DisputeRules.normalizeRefund). */
public record RefundDisputeRequest(@NotNull(message = "Укажите сумму возврата") BigDecimal amount) {}
