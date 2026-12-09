package com.hutka.backend.payments;

import java.util.UUID;

/** Создан платёж по решению администратора (damage_charge или refund); исполнить его нужно после коммита. */
public record AdjustmentScheduledEvent(UUID paymentId) {}
