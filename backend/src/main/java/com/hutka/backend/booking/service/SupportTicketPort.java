package com.hutka.backend.booking.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
/**
 * Точка подключения пакета support (раздел 14), которого ещё нет.
 * Раздел 6.5: при автоскрытии машины по страйкам администратору создаётся тикет urgent, категория «Другое».
 */
public interface SupportTicketPort {

    void createUrgentTicketForAdmin(String subject, String description);

    TripIssueTicket openTripIssue(UUID bookingId, UUID renterId, String subject, String description,
                                 List<String> photos, Instant now);

    record TripIssueTicket(UUID ticketId, boolean created) {}
}
