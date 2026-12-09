import { useState } from 'react'
import { errorMessage } from '@/api/errors'
import { formatDateTime, formatMoney } from '@/shared/lib/format'
import { PAYMENT_KIND_LABEL } from '@/shared/lib/payments'
import { SimulatedMoneyBadge, SimulatedMoneyNotice } from '@/shared/ui/SimulatedMoney'
import { Button } from '@/shared/ui/Button'
import { TextField } from '@/shared/ui/fields'
import { Pill } from '../../components/Pills'
import { useRefundDispute, useRetryDisputePayments } from '../hooks'
import { buildRefundBody, needsManualRetry, paymentStatusLabel, refundAvailability, refundProblem, retryablePayments } from '../logic'
import type { AdminDisputeDetail } from '../types'

/**
 * Деньги по спору, повторы и возврат. По решённому в пользу арендатора спору доступен один возврат
 * в пределах успешного списания за поездку.
 */
export function DisputeMoneySection({ d }: { d: AdminDisputeDetail }) {
  const retry = useRetryDisputePayments(d.id)
  const refund = useRefundDispute(d.id)
  const [amount, setAmount] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)

  const retryable = retryablePayments(d.payments)
  const availability = refundAvailability(d)
  const charge = d.payments.find((p) => p.kind === 'trip_charge' && p.status === 'succeeded')

  function review() {
    const p = refundProblem(amount, charge?.amount)
    setProblem(p)
    if (!p) setConfirming(true)
  }

  return (
    <section aria-labelledby="dispute-money" className="rounded-3xl border border-line bg-surface p-5">
      <h2 id="dispute-money" className="mb-2 font-bold text-fg">
        Деньги
      </h2>

      {d.paymentSimulationEnabled && (
        <SimulatedMoneyNotice>Тестовый режим. Списания и возвраты через тестовый шлюз не переводят деньги.</SimulatedMoneyNotice>
      )}

      {d.payments.length === 0 ? (
        <p className="text-sm text-muted">Платежей по этой брони пока нет.</p>
      ) : (
        <ul className="divide-y divide-line">
          {d.payments.map((p) => (
            <li key={p.id} className="py-2.5 text-sm">
              <div className="flex items-center justify-between gap-3">
                <span className="font-medium text-fg">{PAYMENT_KIND_LABEL[p.kind]}</span>
                <span className="shrink-0 font-semibold text-fg">{formatMoney(p.amount, p.currency)}</span>
              </div>
              <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted">
                <Pill warn={p.status === 'failed'}>{paymentStatusLabel(p.kind, p.status)}</Pill>
                {p.simulated && <SimulatedMoneyBadge />}
                <span>попыток: {p.attempts}</span>
                <span>{formatDateTime(p.updatedAt)}</span>
              </div>
              {p.failureReason && <p className="mt-1 text-xs text-danger">{p.failureReason}</p>}
              {needsManualRetry(p) && <p className="mt-1 text-xs text-muted">Автоповторы закончились, нужен ручной повтор.</p>}
            </li>
          ))}
        </ul>
      )}

      {retryable.length > 0 && (
        <Button variant="outline" loading={retry.isPending} onClick={() => retry.mutate()} className="mt-3 sm:w-auto">
          {retryable.length === 1 ? 'Повторить платёж' : `Повторить платежи (${retryable.length})`}
        </Button>
      )}

      {availability === 'not_paid' && <p className="mt-4 border-t border-line pt-3 text-sm text-muted">Возврат станет доступен после того, как за поездку пройдёт списание.</p>}
      {availability === 'already' && <p className="mt-4 border-t border-line pt-3 text-sm text-muted">Возврат по этой брони уже оформлен, повторный не предусмотрен.</p>}

      {availability === 'available' && charge && (
        <div className="mt-4 space-y-3 border-t border-line pt-4">
          <h3 className="text-sm font-semibold text-fg">Вернуть деньги арендатору</h3>
          {confirming ? (
            <div className="rounded-2xl border border-line bg-surface-2 p-3">
              <p className="text-sm text-fg">
                Вернуть арендатору <span className="font-semibold">{formatMoney(buildRefundBody(amount).amount, charge.currency)}</span>?
                {' '}Возврат оформляется один раз. Комиссия платформы и начисления партнёра уменьшатся пропорционально их долям в исходном списании.
              </p>
              {charge.simulated && <p className="mt-2 text-sm font-medium text-fg">Тестовый возврат без перевода денег.</p>}
              <div className="mt-2 grid grid-cols-2 gap-3">
                <Button variant="dark" loading={refund.isPending} onClick={() => refund.mutate(buildRefundBody(amount), { onSettled: () => setConfirming(false) })}>
                  Вернуть деньги
                </Button>
                <Button variant="outline" disabled={refund.isPending} onClick={() => setConfirming(false)}>
                  Назад
                </Button>
              </div>
            </div>
          ) : (
            <>
              <TextField
                label={`Сумма возврата, ${charge.currency}`}
                name="refundAmount"
                inputMode="decimal"
                value={amount}
                onChange={(e) => {
                  setAmount(e.target.value)
                  setProblem(null)
                }}
                hint={`Максимум ${formatMoney(charge.amount, charge.currency)}. Введите сумму с точностью до копейки.`}
                error={problem ?? undefined}
              />
              {refund.isError && <p role="alert" className="rounded-xl border border-danger/40 bg-surface-2 p-3 text-sm text-fg">{errorMessage(refund.error)}</p>}
              <Button variant="dark" onClick={review} className="sm:w-auto">
                Вернуть деньги
              </Button>
            </>
          )}
        </div>
      )}
    </section>
  )
}
