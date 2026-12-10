CREATE TABLE booking_history (
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    event VARCHAR(40) NOT NULL,
    at TIMESTAMPTZ NOT NULL,
    actor VARCHAR(20) NOT NULL,
    actor_id UUID,
    detail VARCHAR(255),
    new_end_at TIMESTAMPTZ,
    PRIMARY KEY (booking_id, position)
);
