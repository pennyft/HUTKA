ALTER TABLE bookings
    ADD COLUMN pickup_address VARCHAR(255),
    ADD COLUMN return_address VARCHAR(255),
    ADD COLUMN pickup_issue_reported_at TIMESTAMPTZ,
    ADD COLUMN pickup_ready_at TIMESTAMPTZ;

UPDATE bookings b
SET pickup_address = c.address
FROM cars c
WHERE c.id = b.car_id AND b.status IN ('pending', 'active');
