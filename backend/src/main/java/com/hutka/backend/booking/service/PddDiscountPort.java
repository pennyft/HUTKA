package com.hutka.backend.booking.service;

import java.time.Instant;
import java.util.UUID;

public interface PddDiscountPort {
    /** Reserves an eligible discount in the booking creation transaction. */
    boolean reserveDiscount(UUID userId, UUID bookingId, Instant bookingCreatedAt);

    /** Returns whether this booking had a discount reserved at creation. */
    boolean consumeDiscount(UUID bookingId, Instant finishedAt);

    /** Releases an unused reservation without changing its original validity period. */
    void releaseDiscount(UUID bookingId);
}
