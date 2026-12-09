-- V17: журнал денежных и карательных действий администратора (кто, когда, что, по какому спору).
-- Пишется в той же транзакции, что и само действие (AdminActionService.record), поэтому записи нельзя потерять
-- и нельзя получить запись без действия. Строки не изменяются и не удаляются.
-- action без CHECK: новые виды действий добавляются без миграции (как notifications.type в V8).
-- Возможные значения сейчас: dispute_resolved, dispute_refund, payments_retry, user_blocked.

CREATE TABLE admin_actions (
    id             UUID PRIMARY KEY,
    admin_id       UUID        NOT NULL REFERENCES admins (id),
    action         VARCHAR(32) NOT NULL,
    dispute_id     UUID REFERENCES disputes (id),
    booking_id     UUID REFERENCES bookings (id),
    -- пользователь, к которому применено действие (блокировка)
    target_user_id UUID REFERENCES users (id),
    -- сумма ущерба или возврата; NULL, если у действия нет суммы
    amount         NUMERIC(12, 2),
    -- решение по спору, причина блокировки, виды повторённых платежей
    details        VARCHAR(600),
    created_at     TIMESTAMPTZ NOT NULL
);

-- блок «История действий» в карточке спора
CREATE INDEX idx_admin_actions_dispute ON admin_actions (dispute_id, created_at DESC) WHERE dispute_id IS NOT NULL;
-- действия конкретного администратора
CREATE INDEX idx_admin_actions_admin ON admin_actions (admin_id, created_at DESC);
