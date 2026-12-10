ALTER TABLE tickets ADD COLUMN trip_booking_id UUID REFERENCES bookings(id) ON DELETE SET NULL;

CREATE INDEX ix_tickets_trip_booking ON tickets (trip_booking_id, status, created_at)
    WHERE trip_booking_id IS NOT NULL;
CREATE INDEX ix_tickets_trip_queue ON tickets (created_at, id)
    WHERE trip_booking_id IS NOT NULL AND status = 'open';

CREATE TABLE ticket_photos (
    ticket_id UUID NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    url VARCHAR(1024) NOT NULL
);
CREATE INDEX ix_ticket_photos_ticket_id ON ticket_photos (ticket_id);
