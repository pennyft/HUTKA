package com.hutka.backend.payments;

import com.hutka.backend.payments.service.AdjustmentPaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Исполняет платёж по решению админа ПОСЛЕ коммита транзакции, в которой он создан (тот же приём, что PaymentListener):
 * вердикт и запись о платеже фиксируются атомарно, а сбой шлюза их не откатывает. Если исполнение не удалось,
 * платёж остаётся pending/failed, его повторит PaymentSweeper или администратор кнопкой «повторить».
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdjustmentListener {

    private final AdjustmentPaymentService service;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onScheduled(AdjustmentScheduledEvent event) {
        try {
            service.execute(event.paymentId());
        } catch (RuntimeException e) {
            log.error("Платёж по спору {}: исполнение не выполнено, повторит sweeper: {}", event.paymentId(), e.getMessage());
        }
    }
}
