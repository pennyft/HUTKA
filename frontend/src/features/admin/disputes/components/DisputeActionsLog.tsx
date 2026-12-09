import { formatDateTime } from '@/shared/lib/format'
import { SimulatedMoneyBadge } from '@/shared/ui/SimulatedMoney'
import { ACTION_LABEL, actionSummary } from '../logic'
import type { AdminDisputeDetail } from '../types'

/** Журнал действий администраторов по спору (решение, возврат, повтор платежей, блокировка), новые первыми. У споров, решённых до появления журнала, записей нет, блок скрыт. */
export function DisputeActionsLog({ d }: { d: AdminDisputeDetail }) {
  if (d.actions.length === 0) return null
  const simulatedRefund = d.payments.some((p) => p.kind === 'refund' && p.simulated)
  return (
    <section aria-labelledby="dispute-actions" className="rounded-3xl border border-line bg-surface p-5">
      <h2 id="dispute-actions" className="mb-2 font-bold text-fg">
        История действий
      </h2>
      <ol className="space-y-3">
        {d.actions.map((a) => (
          <li key={a.id} className="text-sm">
            <div className="flex justify-between gap-3">
              <span className="font-medium text-fg">{ACTION_LABEL[a.action] ?? a.action}</span>
              <span className="shrink-0 text-xs text-muted">{formatDateTime(a.createdAt)}</span>
            </div>
            <p className="mt-0.5 break-words text-xs text-muted">
              {a.adminName ?? 'Администратор'} · {actionSummary(a, d)}
            </p>
            {a.action === 'dispute_refund' && simulatedRefund && <SimulatedMoneyBadge />}
          </li>
        ))}
      </ol>
    </section>
  )
}
