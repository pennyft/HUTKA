-- Сохраняем прежнее ограничение для списаний и разрешаем возврат обеих частей платежа.
ALTER TABLE payments DROP CONSTRAINT chk_payments_amounts;
ALTER TABLE payments ADD CONSTRAINT chk_payments_amounts CHECK (
    commission_amount + partner_amount = amount
    AND (
        (kind = 'refund' AND amount < 0 AND commission_amount <= 0 AND partner_amount <= 0)
        OR (kind <> 'refund' AND amount > 0 AND commission_amount >= 0 AND partner_amount >= 0)
    )
);

-- Возврат после выплаты может дать отрицательную комиссию в следующей выплате.
ALTER TABLE payouts DROP CONSTRAINT payouts_commission_deducted_check;

ALTER TABLE payouts ADD COLUMN provider VARCHAR(20);
UPDATE payouts SET provider = 'fake' WHERE provider_ref LIKE 'fake-%';
UPDATE payouts po SET provider = 'fake'
WHERE po.status = 'pending' AND po.provider IS NULL
    AND EXISTS (SELECT 1 FROM payments p WHERE p.payout_id = po.id AND p.provider = 'fake')
    AND NOT EXISTS (SELECT 1 FROM payments p WHERE p.payout_id = po.id AND p.provider <> 'fake');
