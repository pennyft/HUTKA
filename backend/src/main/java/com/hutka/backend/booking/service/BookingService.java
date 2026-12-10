package com.hutka.backend.booking.service;

import com.hutka.backend.auth.User;
import com.hutka.backend.auth.UserRepository;
import com.hutka.backend.auth.enums.VerificationStatus;
import com.hutka.backend.booking.Booking;
import com.hutka.backend.booking.BookingRepository;
import com.hutka.backend.booking.BookingRules;
import com.hutka.backend.booking.BookingSpecifications;
import com.hutka.backend.booking.dto.BookingResponse;
import com.hutka.backend.booking.dto.CreateBookingRequest;
import com.hutka.backend.booking.dto.FinishTripRequest;
import com.hutka.backend.booking.dto.StartTripRequest;
import com.hutka.backend.booking.dto.TripIssueRequest;
import com.hutka.backend.booking.enums.BookingStatus;
import com.hutka.backend.booking.event.BookingCancelledEvent;
import com.hutka.backend.booking.event.BookingCreatedEvent;
import com.hutka.backend.booking.event.BookingExtendedEvent;
import com.hutka.backend.booking.event.BookingFinishedEvent;
import com.hutka.backend.booking.event.BookingStartedEvent;
import com.hutka.backend.car.Car;
import com.hutka.backend.car.CarRepository;
import com.hutka.backend.car.enums.BookingMode;
import com.hutka.backend.car.enums.CarStatus;
import com.hutka.backend.car.geo.Coordinates;
import com.hutka.backend.car.geo.GeocodingService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Раздел 6 и переходы статусов 22.1 / 22.2.
 *
 * Решения, которых нет в Hutka.md дословно (см. также комментарии в коде):
 *  - confirmed_at: статус pending покрывает и «ждёт ответа партнёра», и «подтверждена, ждёт старта» (22.1),
 *    поэтому различие хранится в confirmed_at;
 *  - Car.status хранится один на машину, а броней у неё может быть несколько: после отмены/завершения машина
 *    становится available только если других pending-броней нет, иначе остаётся reserved;
 *  - отмена арендатором — только в статусе pending (раздел 6.4).
 *
 * Таймеры (Quartz) ставятся событиями BookingCreated/Started/Finished — см. BookingTimerListener.
 * Автоматические переходы (автоотклонение, no-show, эскалация) — BookingAutomationService.
 */
@Service
@RequiredArgsConstructor
public class BookingService {

    /** Порядок списка броней партнёра; id — для стабильных страниц при одинаковом planned_start_at. */
    private static final Sort PARTNER_BOOKINGS_SORT =
            Sort.by(Sort.Order.desc("plannedStartAt"), Sort.Order.desc("id"));

    private final BookingRepository bookingRepository;
    private final CarRepository carRepository;
    private final UserRepository userRepository;
    private final AvailabilityService availabilityService;
    private final PricingService pricingService;
    private final PddDiscountPort pddDiscountPort;
    private final BookingNotifier notifier;
    private final CarReservations carReservations;
    private final PhotoUrlPolicy photoUrlPolicy;
    private final ApplicationEventPublisher eventPublisher;
    private final RenterRatingGate ratingGate;
    private final DisputePort disputePort;
    private final GeocodingService geocoding;
    private final TransactionTemplate transactionTemplate;
    private final SupportTicketPort supportTickets;

    // ---------------------------------------------------------------- создание (6.1)

    @Transactional
    public BookingResponse create(UUID renterId, CreateBookingRequest request) {
        Car car = lockCar(request.carId());
        Instant now = Instant.now();
        BigDecimal estimate = validateNewBooking(renterId, car, request.plannedStartAt(), request.plannedEndAt(), now, true);

        boolean instant = car.getBookingMode() == BookingMode.instant;
        Booking booking = Booking.builder()
                .renterId(renterId)
                .carId(car.getId())
                .plannedStartAt(request.plannedStartAt())
                .plannedEndAt(request.plannedEndAt())
                .pickupAddress(car.getAddress())
                .pricePerHour(car.getPricePerHour())
                .priceEstimate(estimate)
                .createdAt(now)
                .confirmedAt(instant ? now : null)
                .build();
        if (instant) booking.recordHistory("confirmed", now, "system", null, null, null);
        booking = bookingRepository.save(booking);
        pddDiscountPort.reserveDiscount(renterId, booking.getId(), booking.getCreatedAt());

        // Раздел 22.2: available → reserved при создании брони. Если машина уже in_trip/reserved по другой брони — статус не трогаем.
        if (car.getStatus() == CarStatus.available) {
            car.setStatus(CarStatus.reserved);
        }

        notifier.bookingCreated(booking, car);
        eventPublisher.publishEvent(new BookingCreatedEvent(
                booking.getId(), booking.getCreatedAt(), booking.getPlannedStartAt(), booking.getPlannedEndAt(), !instant));
        return toDetail(booking, car);
    }

    @Transactional(readOnly = true)
    public void checkAvailability(UUID renterId, UUID carId, Instant start, Instant end) {
        Car car = carRepository.findById(carId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Машина не найдена"));
        validateNewBooking(renterId, car, start, end, Instant.now(), false);
    }

    private BigDecimal validateNewBooking(UUID renterId, Car car, Instant start, Instant end, Instant now,
                                          boolean lockPartner) {
        requireVerified(renterId);
        if (ratingGate.isBookingBlocked(renterId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Бронирование недоступно: рейтинг ниже допустимого. Вы можете обратиться в поддержку");
        }
        UUID partnerId = car.getPartnerId();
        if (partnerId.equals(renterId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Нельзя бронировать собственную машину");
        }
        if ((lockPartner ? userRepository.findByIdForUpdate(partnerId) : userRepository.findById(partnerId))
                .map(User::isBlocked).orElse(true)) {
            throw conflict("Машина недоступна для бронирования");
        }
        availabilityService.assertCanBook(car, start, end, now);
        BigDecimal estimate = pricingService.estimate(start, end, car.getPricePerHour());
        if (estimate.compareTo(BookingRules.MAX_AMOUNT) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Слишком длительная аренда");
        }
        return estimate;
    }

    // ---------------------------------------------------------------- ответ партнёра (6.1, 10.4)

    @Transactional
    public BookingResponse approve(UUID partnerId, UUID bookingId) {
        Booking booking = lockBooking(bookingId);
        Car car = lockCar(booking.getCarId());
        requireCarOwner(car, partnerId);
        requireAwaitingPartnerResponse(booking);

        booking.setConfirmedAt(Instant.now());
        booking.recordHistory("confirmed", booking.getConfirmedAt(), "partner", partnerId, null, null);
        notifier.statusChanged(booking, car);
        return toDetail(booking, car);
    }

    @Transactional
    public BookingResponse decline(UUID partnerId, UUID bookingId, String reason) {
        Booking booking = lockBooking(bookingId);
        Car car = lockCar(booking.getCarId());
        requireCarOwner(car, partnerId);
        requireAwaitingPartnerResponse(booking);

        booking.setStatus(BookingStatus.cancelled);
        booking.setDeclineReason(reason);
        booking.recordHistory("declined", Instant.now(), "partner", partnerId, reason, null);
        booking.setPickupAddress(car.getAddress());
        pddDiscountPort.releaseDiscount(booking.getId());
        carReservations.releaseIfNoOtherPending(car, booking);
        notifier.partnerDeclined(booking, car);
        eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId()));
        return toDetail(booking, car);
    }

    // ---------------------------------------------------------------- начало и завершение (6.2, 6.3)

    @Transactional
    public BookingResponse start(UUID renterId, UUID bookingId, StartTripRequest request) {
        photoUrlPolicy.validate(request.photosBefore());
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        Car car = lockCar(booking.getCarId());

        if (booking.getStatus() != BookingStatus.pending) {
            throw conflict("Поездку можно начать только по ожидающей брони");
        }
        if (booking.getConfirmedAt() == null) {
            throw conflict("Партнёр ещё не подтвердил бронь");
        }
        Instant now = Instant.now();
        Instant plannedStart = booking.getPlannedStartAt();
        if (!now.isBefore(BookingRules.startDeadline(plannedStart, booking.getPlannedEndAt()))) {
            throw conflict("Время начала поездки истекло");
        }
        if (now.isBefore(plannedStart.minus(BookingRules.EARLY_START_WINDOW))) {
            throw conflict("Начать поездку можно максимум за 30 минут до планового времени");
        }
        if (car.getStatus() != CarStatus.reserved) {
            throw conflict("Машина сейчас недоступна для начала поездки");
        }
        if (now.isBefore(plannedStart) && !availabilityService.canStartEarlier(car, now, plannedStart)) {
            throw conflict("Машина недоступна для раннего старта. Попробуйте позже");
        }

        booking.setPickupAddress(car.getAddress());
        booking.setPhotosBefore(new ArrayList<>(request.photosBefore()));
        booking.setPickupOdometerKm(request.odometerKm());
        booking.setPickupFuelOrChargePercent(request.fuelOrChargePercent());
        String damage = request.existingDamage();
        booking.setPickupExistingDamage(damage == null || damage.isBlank() ? null : damage.strip());
        booking.setActualStartAt(now);
        booking.setStatus(BookingStatus.active);
        car.setStatus(CarStatus.in_trip); // 22.2: reserved → in_trip, когда загружено фото «до»

        notifier.statusChanged(booking, car);
        eventPublisher.publishEvent(new BookingStartedEvent(booking.getId(), booking.getPlannedEndAt()));
        return toDetail(booking, car);
    }

    public BookingResponse finish(UUID renterId, UUID bookingId, FinishTripRequest request) {
        Instant finishedAt = Instant.now();
        photoUrlPolicy.validate(request.photosAfter());
        Booking current = bookingRepository.findById(bookingId).orElseThrow(BookingService::bookingNotFound);
        requireRenter(current, renterId);
        requireActive(current);
        Car currentCar = carRepository.findById(current.getCarId()).orElseThrow(BookingService::bookingNotFound);
        String address = request.returnAddress().strip();
        boolean knownLocation = currentCar.getAddress().equalsIgnoreCase(address)
                && currentCar.getLatitude() != null && currentCar.getLongitude() != null;
        Coordinates coordinates = knownLocation
                ? new Coordinates(currentCar.getLatitude(), currentCar.getLongitude())
                : geocoding.geocode(address);
        String canonicalAddress = knownLocation ? currentCar.getAddress() : address;
        return transactionTemplate.execute(status -> finishLocked(renterId, bookingId, request, canonicalAddress,
                coordinates, finishedAt));
    }

    private BookingResponse finishLocked(UUID renterId, UUID bookingId, FinishTripRequest request,
                                         String returnAddress, Coordinates coordinates, Instant requestedEnd) {
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        Car car = lockCar(booking.getCarId());
        requireActive(booking);

        Instant now = requestedEnd.isBefore(booking.getActualStartAt()) ? booking.getActualStartAt() : requestedEnd;
        boolean discount = pddDiscountPort.consumeDiscount(booking.getId(), now);
        PricingService.PriceBreakdown price = pricingService.calculateFinal(
                booking.getActualStartAt(), now, booking.getPlannedEndAt(), booking.getPricePerHour(), discount);

        booking.setPhotosAfter(new ArrayList<>(request.photosAfter()));
        booking.setReturnOdometerKm(request.odometerKm());
        booking.setReturnFuelOrChargePercent(request.fuelOrChargePercent());
        booking.setActualEndAt(now);
        booking.setReturnAddress(returnAddress);
        booking.recordHistory("trip_finished", now, "renter", renterId, returnAddress, null);
        booking.setOverdueHours(price.overdueHours());
        booking.setPddDiscountApplied(discount);
        booking.setDiscountAmount(price.discountAmount());
        booking.setFinalPrice(price.finalPrice());
        booking.setStatus(BookingStatus.finished);

        boolean carInTrip = car.getStatus() == CarStatus.in_trip;
        boolean carHeldBySettledDispute = car.getStatus() == CarStatus.under_review
                && booking.getEscalatedAt() != null
                && !disputePort.hasOpenDispute(booking.getId());
        if (carInTrip || carHeldBySettledDispute) {
            boolean hasOtherPending = bookingRepository
                    .existsByCarIdAndStatusAndIdNot(car.getId(), BookingStatus.pending, booking.getId());
            car.setStatus(hasOtherPending ? CarStatus.reserved : CarStatus.available);
        }

        boolean addressChanged = !car.getAddress().equals(returnAddress);
        car.setAddress(returnAddress);
        car.setLatitude(coordinates.latitude());
        car.setLongitude(coordinates.longitude());
        if (addressChanged) {
            bookingRepository.findByCarIdAndStatusAndPlannedEndAtAfter(car.getId(), BookingStatus.pending, now)
                    .stream()
                    .filter(b -> now.isBefore(BookingRules.startDeadline(b.getPlannedStartAt(), b.getPlannedEndAt())))
                    .forEach(b -> notifier.pickupChanged(b, car));
        }

        notifier.statusChanged(booking, car);
        eventPublisher.publishEvent(new BookingFinishedEvent(booking.getId()));
        return toDetail(booking, car);
    }

    @Transactional
    public BookingResponse extend(UUID renterId, UUID bookingId, Instant expectedEnd) {
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        requireActive(booking);
        Car car = lockCar(booking.getCarId());
        Instant currentEnd = booking.getPlannedEndAt();
        if (expectedEnd.equals(currentEnd.minus(BookingRules.EXTENSION_STEP))) {
            return toDetail(booking, car);
        }
        if (!Instant.now().isBefore(currentEnd) || booking.getEscalatedAt() != null) {
            throw conflict("Поездку можно продлить до планового времени возврата");
        }
        if (!expectedEnd.equals(currentEnd)) {
            throw conflict("Время возврата изменилось. Обновите бронь и повторите попытку");
        }
        Instant newEnd = currentEnd.plus(BookingRules.EXTENSION_STEP);
        availabilityService.assertCanExtend(car, currentEnd, newEnd);
        BigDecimal estimate = pricingService.estimate(booking.getPlannedStartAt(), newEnd, booking.getPricePerHour());
        if (estimate.compareTo(BookingRules.MAX_AMOUNT) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Слишком длительная аренда");
        }
        booking.setPlannedEndAt(newEnd);
        booking.recordHistory("trip_extended", Instant.now(), "renter", renterId, null, newEnd);
        booking.setPriceEstimate(estimate);
        notifier.tripExtended(booking, car);
        eventPublisher.publishEvent(new BookingExtendedEvent(bookingId, newEnd));
        return toDetail(booking, car);
    }

    private static void requireActive(Booking booking) {
        if (booking.getStatus() != BookingStatus.active) {
            throw conflict("Завершить можно только начатую поездку");
        }
    }

    @Transactional
    public BookingResponse reportPickupIssue(UUID renterId, UUID bookingId, String description) {
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        Car car = lockCar(booking.getCarId());
        Instant now = requirePickupWindow(booking);
        if (booking.getPickupIssueReportedAt() == null) {
            booking.setPickupIssueReportedAt(now);
            supportTickets.createUrgentTicketForAdmin("Проблема с получением автомобиля",
                    "Бронь %s, автомобиль %s, арендатор %s. %s".formatted(bookingId, car.getId(), renterId, description.strip()));
        }
        return toDetail(booking, car);
    }

    @Transactional
    public SupportTicketPort.TripIssueTicket reportTripIssue(UUID renterId, UUID bookingId,
                                                            TripIssueRequest request) {
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        if (booking.getStatus() != BookingStatus.active) {
            throw conflict("Сообщить о проблеме можно во время активной поездки");
        }
        List<String> photos = request.photos() == null ? List.of() : request.photos();
        photoUrlPolicy.validate(photos);
        Instant now = Instant.now();
        String reason = request.reason().label();
        var ticket = supportTickets.openTripIssue(bookingId, renterId, "Проблема в поездке · " + reason,
                request.description().strip(), photos, now);
        if (ticket.created()) booking.recordHistory("trip_issue", now, "renter", renterId, reason, null);
        return ticket;
    }

    @Transactional
    public BookingResponse markPickupReady(UUID partnerId, UUID bookingId) {
        Booking booking = lockBooking(bookingId);
        Car car = lockCar(booking.getCarId());
        requireCarOwner(car, partnerId);
        Instant now = requirePickupWindow(booking);
        if (car.getStatus() != CarStatus.reserved || (now.isBefore(booking.getPlannedStartAt())
                && !availabilityService.canStartEarlier(car, now, booking.getPlannedStartAt()))) {
            throw conflict("Машина сейчас недоступна для выдачи");
        }
        if (booking.getPickupReadyAt() == null) booking.setPickupReadyAt(now);
        return toDetail(booking, car);
    }

    private static Instant requirePickupWindow(Booking booking) {
        Instant now = Instant.now();
        Instant start = booking.getPlannedStartAt();
        if (booking.getStatus() != BookingStatus.pending || booking.getConfirmedAt() == null
                || now.isBefore(start.minus(BookingRules.EARLY_START_WINDOW))
                || !now.isBefore(BookingRules.startDeadline(start, booking.getPlannedEndAt()))) {
            throw conflict("Действие доступно во время выдачи машины по подтверждённой брони");
        }
        return now;
    }

    // ---------------------------------------------------------------- отмена (6.4)

    @Transactional
    public BookingResponse cancel(UUID renterId, UUID bookingId) {
        Booking booking = lockBooking(bookingId);
        requireRenter(booking, renterId);
        Car car = lockCar(booking.getCarId());

        if (booking.getStatus() != BookingStatus.pending) {
            throw conflict("Отменить можно только бронь, поездка по которой ещё не начата");
        }

        booking.setStatus(BookingStatus.cancelled);
        booking.setPickupAddress(car.getAddress());
        booking.recordHistory("cancelled", Instant.now(), "renter", renterId, null, null);
        pddDiscountPort.releaseDiscount(booking.getId());
        carReservations.releaseIfNoOtherPending(car, booking);
        notifier.statusChanged(booking, car);
        eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId()));
        return toDetail(booking, car);
    }

    // ---------------------------------------------------------------- чтение

    @Transactional(readOnly = true)
    public List<BookingResponse> findForRenter(UUID renterId, BookingStatus status) {
        Specification<Booking> spec = BookingSpecifications.renter(renterId)
                .and(BookingSpecifications.status(status));
        return toListResponses(bookingRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt")), Map.of());
    }

    /** Раздел 10.4: входящие брони по всем машинам партнёра с фильтрами по статусу, машине, дате (весь список). */
    @Transactional(readOnly = true)
    public List<BookingResponse> findForPartner(UUID partnerId, BookingStatus status, UUID carId, Instant from, Instant to) {
        List<UUID> carIds = carRepository.findIdsByPartnerId(partnerId);
        if (carIds.isEmpty()) {
            return List.of();
        }
        List<Booking> bookings = bookingRepository.findAll(
                partnerBookingsSpec(carIds, status, carId, from, to), PARTNER_BOOKINGS_SORT);
        return toPartnerResponses(bookings);
    }

    /** Те же брони постранично (page с 0): у партнёра с большой историей полный список слишком тяжёлый. */
    @Transactional(readOnly = true)
    public Page<BookingResponse> findPageForPartner(UUID partnerId, BookingStatus status, UUID carId,
                                                    Instant from, Instant to, int page, int size) {
        List<UUID> carIds = carRepository.findIdsByPartnerId(partnerId);
        PageRequest pageRequest = PageRequest.of(page, size, PARTNER_BOOKINGS_SORT);
        if (carIds.isEmpty()) {
            return Page.empty(pageRequest);
        }
        Page<Booking> result = bookingRepository.findAll(
                partnerBookingsSpec(carIds, status, carId, from, to), pageRequest);
        return new PageImpl<>(toPartnerResponses(result.getContent()), pageRequest, result.getTotalElements());
    }

    private static Specification<Booking> partnerBookingsSpec(List<UUID> carIds, BookingStatus status, UUID carId,
                                                              Instant from, Instant to) {
        return BookingSpecifications.carIn(carIds)
                .and(BookingSpecifications.status(status))
                .and(BookingSpecifications.car(carId))
                .and(BookingSpecifications.plannedStartFrom(from))
                .and(BookingSpecifications.plannedStartBefore(to));
    }

    /** Имена арендаторов подгружаются одним запросом на весь список (без N+1). Наружу — только имя, без фамилии. */
    private List<BookingResponse> toPartnerResponses(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (User renter : userRepository.findAllById(bookings.stream().map(Booking::getRenterId).distinct().toList())) {
            names.put(renter.getId(), renter.getFirstName());
        }
        return toListResponses(bookings, names);
    }

    private List<BookingResponse> toListResponses(List<Booking> bookings, Map<UUID, String> renterNames) {
        Map<UUID, Car> cars = new HashMap<>();
        carRepository.findAllById(bookings.stream().map(Booking::getCarId).distinct().toList())
                .forEach(car -> cars.put(car.getId(), car));
        return bookings.stream()
                .map(b -> toResponse(b, cars.get(b.getCarId()), renterNames.get(b.getRenterId()), null))
                .toList();
    }

    /** Бронь видят арендатор и партнёр машины; для остальных она «не существует» (404, а не 403 — как в CarService). */
    @Transactional(readOnly = true)
    public BookingResponse findById(UUID userId, UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId).orElseThrow(BookingService::bookingNotFound);
        Car car = carRepository.findById(booking.getCarId()).orElse(null);
        if (!booking.getRenterId().equals(userId) && (car == null || !car.getPartnerId().equals(userId))) {
            throw bookingNotFound();
        }
        return toDetail(booking, car);
    }

    // ---------------------------------------------------------------- внутреннее

    /** Раздел 2: бронирование доступно только verified-пользователю. */
    private void requireVerified(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
        if (user.getVerificationStatus() != VerificationStatus.verified) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Бронирование доступно после подтверждения водительского удостоверения");
        }
    }

    /** Заявка ждёт ответа: бронь pending, ещё не подтверждена и не вышли 6 часов (раздел 6.1). */
    private void requireAwaitingPartnerResponse(Booking booking) {
        if (booking.getStatus() != BookingStatus.pending || booking.getConfirmedAt() != null) {
            throw conflict("Заявка уже обработана");
        }
        if (!Instant.now().isBefore(booking.getCreatedAt().plus(BookingRules.REQUEST_TO_BOOK_RESPONSE_TIMEOUT))) {
            throw conflict("Время ответа на заявку истекло");
        }
    }

    @Transactional
    public BookingResponse forceCloseByAdmin(UUID bookingId, UUID adminId) {
        Booking booking = lockBooking(bookingId);
        Car car = lockCar(booking.getCarId());

        if (booking.getStatus() != BookingStatus.active) {
            throw conflict("Принудительно закрыть можно только начатую поездку");
        }
        if (booking.getEscalatedAt() == null) {
            throw conflict("Бронь не была передана в спор");
        }
        if (disputePort.hasOpenDispute(booking.getId())) {
            throw conflict("Сначала нужно решить спор по этой брони");
        }

        Instant end = booking.getEscalatedAt();
        boolean discount = pddDiscountPort.consumeDiscount(booking.getId(), end);
        PricingService.PriceBreakdown price = pricingService.calculateFinal(
                booking.getActualStartAt(), end, booking.getPlannedEndAt(), booking.getPricePerHour(), discount);

        booking.setActualEndAt(end);
        booking.recordHistory("trip_force_closed", Instant.now(), "admin", adminId, null, null);
        booking.setOverdueHours(price.overdueHours());
        booking.setPddDiscountApplied(discount);
        booking.setDiscountAmount(price.discountAmount());
        booking.setFinalPrice(price.finalPrice());
        booking.setStatus(BookingStatus.finished);

        if (car.getStatus() == CarStatus.under_review) {
            boolean hasOtherPending = bookingRepository
                    .existsByCarIdAndStatusAndIdNot(car.getId(), BookingStatus.pending, booking.getId());
            car.setStatus(hasOtherPending ? CarStatus.reserved : CarStatus.available);
        }

        notifier.statusChanged(booking, car);
        eventPublisher.publishEvent(new BookingFinishedEvent(booking.getId()));
        return toDetail(booking, car);
    }

    private Booking lockBooking(UUID bookingId) {
        return bookingRepository.findByIdForUpdate(bookingId).orElseThrow(BookingService::bookingNotFound);
    }

    private Car lockCar(UUID carId) {
        return carRepository.findByIdForUpdate(carId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Машина не найдена"));
    }

    private void requireRenter(Booking booking, UUID renterId) {
        if (!booking.getRenterId().equals(renterId)) {
            throw bookingNotFound();
        }
    }

    private void requireCarOwner(Car car, UUID partnerId) {
        if (!car.getPartnerId().equals(partnerId)) {
            throw bookingNotFound();
        }
    }

    private BookingResponse toDetail(Booking booking, Car car) {
        Instant startAvailableAt = null;
        if (car != null && booking.getStatus() == BookingStatus.pending && booking.getConfirmedAt() != null) {
            Instant start = booking.getPlannedStartAt();
            Instant earliest = start.minus(BookingRules.EARLY_START_WINDOW);
            Instant now = Instant.now();
            Instant from = now.isAfter(earliest) ? now : earliest;
            startAvailableAt = from.isBefore(start) && availabilityService.canStartEarlier(car, from, start)
                    ? earliest : start;
        }
        return toResponse(booking, car, null, startAvailableAt);
    }

    private BookingResponse toResponse(Booking b, Car car, String renterName, Instant startAvailableAt) {
        String carName = car == null ? null : car.getMake() + " " + car.getModel();
        String pickup = b.getStatus() == BookingStatus.pending && car != null ? car.getAddress() : b.getPickupAddress();
        boolean unavailable = b.getStatus() == BookingStatus.pending && (car == null || car.getStatus() != CarStatus.reserved);
        return new BookingResponse(
                b.getId(), b.getRenterId(), b.getCarId(), b.getStatus(),
                b.getPlannedStartAt(), b.getPlannedEndAt(), b.getActualStartAt(), b.getActualEndAt(),
                List.copyOf(b.getPhotosBefore()), List.copyOf(b.getPhotosAfter()),
                b.getPricePerHour(), b.getPriceEstimate(), b.getFinalPrice(),
                b.isPddDiscountApplied(), b.getDiscountAmount(), b.getOverdueHours(),
                b.getConfirmedAt(), b.getDeclineReason(), b.getCreatedAt(), renterName, carName,
                pickup, b.getReturnAddress(), startAvailableAt, unavailable, b.getPickupIssueReportedAt(), b.getPickupReadyAt(),
                inspection(b.getPickupOdometerKm(), b.getPickupFuelOrChargePercent(), b.getPickupExistingDamage()),
                inspection(b.getReturnOdometerKm(), b.getReturnFuelOrChargePercent(), null));
    }

    private static BookingResponse.Inspection inspection(Integer odometerKm, Integer fuelOrChargePercent, String existingDamage) {
        if (odometerKm == null || fuelOrChargePercent == null) return null;
        return new BookingResponse.Inspection(odometerKm, fuelOrChargePercent, existingDamage);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException bookingNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Бронирование не найдено");
    }
}
