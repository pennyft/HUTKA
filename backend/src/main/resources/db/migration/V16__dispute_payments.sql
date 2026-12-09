-- V16: деньги по спорам: списание ущерба с арендатора (damage_charge) и возврат арендатору (refund).
-- В V14 у payments стоят CHECK-ограничения только под trip_charge (kind IN ('trip_charge'), amount > 0,
-- partner_amount >= 0, commission_amount + partner_amount = amount). Возврат хранится как строка с ОТРИЦАТЕЛЬНЫМИ
-- суммами (amount = -X, commission_amount = 0, partner_amount = -X): тогда баланс партнёра «до следующей выплаты»
-- (сумма partner_amount) и отчёты автоматически уменьшаются на сумму возврата.
-- Имена автосозданных CHECK в V14 не заданы, поэтому находим и удаляем их по каталогу, затем создаём полный набор заново.

DO $$
DECLARE c RECORD;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint WHERE conrelid = 'payments'::regclass AND contype = 'c' LOOP
        EXECUTE format('ALTER TABLE payments DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;

ALTER TABLE payments ADD CONSTRAINT chk_payments_kind
    CHECK (kind IN ('trip_charge', 'damage_charge', 'refund'));
ALTER TABLE payments ADD CONSTRAINT chk_payments_status
    CHECK (status IN ('pending', 'succeeded', 'failed'));
ALTER TABLE payments ADD CONSTRAINT chk_payments_commission_percent
    CHECK (commission_percent BETWEEN 0 AND 100);
ALTER TABLE payments ADD CONSTRAINT chk_payments_amounts CHECK (
    (kind = 'refund' AND amount < 0 AND commission_amount = 0 AND partner_amount = amount)
    OR
    (kind <> 'refund' AND amount > 0 AND commission_amount >= 0 AND partner_amount >= 0
        AND commission_amount + partner_amount = amount)
);
-- в выплату попадают только успешные платежи (как в V14)
ALTER TABLE payments ADD CONSTRAINT chk_payments_payout
    CHECK (payout_id IS NULL OR status = 'succeeded');

-- карточка спора и повторы: все платежи одной брони
CREATE INDEX IF NOT EXISTS idx_payments_booking ON payments (booking_id);
