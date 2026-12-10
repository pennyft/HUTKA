package com.hutka.backend.booking;

import com.hutka.backend.booking.agreement.AgreementService;
import com.hutka.backend.booking.dto.*;
import com.hutka.backend.booking.enums.BookingStatus;
import com.hutka.backend.booking.service.BookingService;
import com.hutka.backend.booking.service.SupportTicketPort.TripIssueTicket;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Раздел 23.3 + approve/decline партнёра (6.1, 10.4). Принципал — UUID пользователя из JwtAuthFilter. */
@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final AgreementService agreementService;

    @PostMapping
    public ResponseEntity<BookingResponse> create(@AuthenticationPrincipal UUID userId,
                                                  @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.create(userId, request));
    }

    @GetMapping("/availability")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkAvailability(@AuthenticationPrincipal UUID userId, @RequestParam UUID carId,
                                  @RequestParam Instant start, @RequestParam Instant end) {
        bookingService.checkAvailability(userId, carId, start, end);
    }

    @PostMapping("/{id}/extend")
    public BookingResponse extend(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                  @RequestParam Instant expectedEnd) {
        return bookingService.extend(userId, id, expectedEnd);
    }

    /** Мои брони как арендатора, опционально по статусу. */
    @GetMapping
    public List<BookingResponse> myBookings(@AuthenticationPrincipal UUID userId,
                                            @RequestParam(required = false) BookingStatus status) {
        return bookingService.findForRenter(userId, status);
    }

    @GetMapping("/{id}")
    public BookingResponse get(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return bookingService.findById(userId, id);
    }

    @PostMapping("/{id}/approve")
    public BookingResponse approve(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return bookingService.approve(userId, id);
    }

    @PostMapping("/{id}/decline")
    public BookingResponse decline(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                   @Valid @RequestBody DeclineBookingRequest request) {
        return bookingService.decline(userId, id, request.reason());
    }

    @PostMapping("/{id}/start")
    public BookingResponse start(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                 @Valid @RequestBody StartTripRequest request) {
        return bookingService.start(userId, id, request);
    }

    @PostMapping("/{id}/finish")
    public BookingResponse finish(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                  @Valid @RequestBody FinishTripRequest request) {
        return bookingService.finish(userId, id, request);
    }

    @PostMapping("/{id}/pickup-issue")
    public BookingResponse reportPickupIssue(@AuthenticationPrincipal UUID userId, @PathVariable UUID id,
                                             @Valid @RequestBody PickupIssueRequest request) {
        return bookingService.reportPickupIssue(userId, id, request.description());
    }

    @PostMapping("/{id}/trip-issue")
    public TripIssueTicket reportTripIssue(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID id, @Valid @RequestBody TripIssueRequest request) {
        return bookingService.reportTripIssue(userId, id, request);
    }

    @PostMapping("/{id}/pickup-ready")
    public BookingResponse markPickupReady(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return bookingService.markPickupReady(userId, id);
    }

    public record PickupIssueRequest(
            @NotBlank(message = "Опишите проблему")
            @Size(max = 500, message = "Описание не длиннее 500 символов") String description) {}

    /** Раздел 6.6 / 23.3: повторное скачивание PDF-договора после завершения поездки (арендатор или партнёр). */
    @GetMapping("/{id}/agreement")
    public ResponseEntity<byte[]> agreement(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        byte[] pdf = agreementService.getPdf(userId, id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("hutka-agreement-" + id + ".pdf").build().toString())
                .body(pdf);
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancel(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        return bookingService.cancel(userId, id);
    }
}
