package com.hutka.backend.booking;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.Instant;
import java.util.UUID;

@Embeddable
public record BookingHistoryEntry(
        @Column(nullable = false, length = 40) String event,
        @Column(nullable = false) Instant at,
        @Column(nullable = false, length = 20) String actor,
        @Column(name = "actor_id") UUID actorId,
        @Column(length = 255) String detail,
        @Column(name = "new_end_at") Instant newEndAt) {}
