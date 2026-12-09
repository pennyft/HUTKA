ALTER TABLE pdd_test_attempts
    ADD COLUMN question_snapshot JSONB;

-- Preserve the ordered content still available for attempts already issued.
UPDATE pdd_test_attempts AS a
SET question_snapshot = COALESCE((
    SELECT jsonb_agg(jsonb_build_object(
        'id', q.id,
        'text', q.text,
        'variants', q.variants,
        'correctIndex', q.correct_index
    ) ORDER BY issued.position)
    FROM jsonb_array_elements_text(a.question_ids) WITH ORDINALITY AS issued(id, position)
    JOIN pdd_questions AS q ON q.id = issued.id::uuid
), '[]'::jsonb)
WHERE a.status = 'in_progress';

-- Give each unused coupon to the earliest eligible booking that can still finish.
WITH reservations AS (
    SELECT d.id AS discount_id, candidate.id AS booking_id
    FROM pdd_discounts AS d
    CROSS JOIN LATERAL (
        SELECT b.id
        FROM bookings AS b
        WHERE b.renter_id = d.user_id
          AND b.status IN ('pending', 'active')
          AND b.created_at >= d.granted_at
          AND b.created_at < d.expires_at
        ORDER BY b.created_at, b.id
        LIMIT 1
    ) AS candidate
    WHERE d.used_at IS NULL AND d.booking_id IS NULL
)
UPDATE pdd_discounts AS d
SET booking_id = r.booking_id
FROM reservations AS r
WHERE d.id = r.discount_id;

CREATE UNIQUE INDEX uq_pdd_discounts_booking ON pdd_discounts (booking_id)
    WHERE booking_id IS NOT NULL;
