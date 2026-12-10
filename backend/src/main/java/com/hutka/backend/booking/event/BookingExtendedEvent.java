package com.hutka.backend.booking.event;

import java.time.Instant;
import java.util.UUID;

public record BookingExtendedEvent(UUID bookingId, Instant plannedEndAt) {}
