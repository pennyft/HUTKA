package com.hutka.backend.pddtest.service;

import com.hutka.backend.booking.service.PddDiscountPort;
import com.hutka.backend.pddtest.PddDiscount;
import com.hutka.backend.pddtest.PddDiscountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;


@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PddDiscountService implements PddDiscountPort {

    private final PddDiscountRepository discounts;


    @Override
    public boolean reserveDiscount(UUID userId, UUID bookingId, Instant bookingCreatedAt) {
        List<PddDiscount> valid = discounts.findValidForUpdate(userId, bookingCreatedAt, PageRequest.of(0, 1));
        if (valid.isEmpty()) {
            return false;
        }
        valid.getFirst().setBookingId(bookingId);
        return true;
    }

    @Override
    public boolean consumeDiscount(UUID bookingId, Instant finishedAt) {
        return discounts.findByBookingIdForUpdate(bookingId).map(discount -> {
            if (discount.getUsedAt() == null) {
                discount.setUsedAt(finishedAt);
            }
            return true;
        }).orElse(false);
    }

    @Override
    public void releaseDiscount(UUID bookingId) {
        discounts.findByBookingIdForUpdate(bookingId)
                .filter(discount -> discount.getUsedAt() == null)
                .ifPresent(discount -> discount.setBookingId(null));
    }
}
