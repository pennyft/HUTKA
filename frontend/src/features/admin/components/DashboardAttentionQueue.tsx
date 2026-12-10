import { useState } from 'react'
import { Link } from 'react-router'
import { errorMessage } from '@/api/errors'
import { formatDateTime, formatMoney } from '@/shared/lib/format'
import { Button } from '@/shared/ui/Button'
import { SimulatedMoneyBadge } from '@/shared/ui/SimulatedMoney'
import { Skeleton } from '@/shared/ui/Skeleton'
import { ATTENTION_PAGE_SIZE } from '../api'
import { useDashboardAttention } from '../hooks'
import type { DashboardAttentionKind, DashboardQueues } from '../types'
import { Pager } from './Pager'

const QUEUES = [
  { kind: 'trip_issue', count: 'tripIssues', label: 'Проблемы в поездках', dateLabel: 'Обращение создано' },
  { kind: 'overdue_trip', count: 'overdueTrips', label: 'Просроченные поездки', dateLabel: 'Плановый возврат' },
  { kind: 'failed_refund', count: 'failedRefunds', label: 'Неудачные возвраты денег', dateLabel: 'Последняя попытка' },
  { kind: 'open_dispute', count: 'openDisputes', label: 'Открытые споры', dateLabel: 'Спор открыт' },
] as const

export function DashboardAttentionQueue({ queues }: { queues: DashboardQueues }) {
  const [selected, setSelected] = useState<{ kind: DashboardAttentionKind; page: number } | null>(null)
  const category = QUEUES.find((queue) => queue.kind === selected?.kind)
    ?? QUEUES.find((queue) => queues[queue.count] > 0)
    ?? QUEUES[0]
  const page = selected?.page ?? 0
  const setPage = (nextPage: number) => setSelected({ kind: category.kind, page: nextPage })
  const list = useDashboardAttention(category.kind, page)

  return (
    <section aria-labelledby="attention-title" aria-busy={list.isPending} className="rounded-3xl border border-line bg-surface p-4 sm:p-5">
      <h2 id="attention-title" className="text-lg font-bold text-fg">Требуют внимания</h2>
      <div role="group" aria-label="Тип записи" className="my-3 flex flex-wrap gap-2">
        {QUEUES.map((queue) => (
          <button
            key={queue.kind}
            type="button"
            aria-pressed={queue.kind === category.kind}
            onClick={() => setSelected({ kind: queue.kind, page: 0 })}
            className={`min-h-9 rounded-full border px-3 text-sm transition-colors ${queue.kind === category.kind ? 'border-primary bg-accent font-medium text-accent-fg' : 'border-line text-fg hover:bg-surface-2'}`}
          >
            {queue.label} · {queue.kind === category.kind && list.data ? list.data.total : queues[queue.count]}
          </button>
        ))}
      </div>

      {list.isPending ? (
        <Skeleton className="h-20 rounded-xl" aria-hidden />
      ) : list.isError ? (
        <div>
          <p role="alert" className="mb-2 text-sm text-fg">{errorMessage(list.error)}</p>
          <Button variant="outline" onClick={() => list.refetch()} className="sm:w-auto">Повторить</Button>
        </div>
      ) : list.data.items.length === 0 ? (
        <div>
          <p className="text-sm text-muted">
            {list.data.total > 0 ? 'Эта страница опустела.' : 'В этой очереди сейчас нет записей.'}
          </p>
          {list.data.total > 0 && (
            <Button variant="outline" onClick={() => setPage(0)} className="mt-2 sm:w-auto">На первую страницу</Button>
          )}
        </div>
      ) : (
        <>
          <ul className="divide-y divide-line border-t border-line">
            {list.data.items.map((item) => (
              <li key={item.id}>
                <Link
                  to={category.kind === 'trip_issue' ? `/admin/tickets/${item.id}` :
                    item.disputeId ? `/admin/disputes/${item.disputeId}` : `/admin/bookings/${item.bookingId}`}
                  className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 px-2 py-3 transition-colors hover:bg-surface-2"
                >
                  <span>
                    <span className="block text-sm font-semibold text-fg">{item.subject ?? `Бронь ${item.bookingId.slice(0, 8)}`}</span>
                    <span className="block text-xs text-muted">{category.dateLabel} · {formatDateTime(item.at)}</span>
                  </span>
                  <span className="flex flex-wrap items-center gap-2">
                    {item.amount !== null && <span className="text-sm font-semibold text-fg">{formatMoney(item.amount, item.currency ?? undefined)}</span>}
                    {item.simulated && <SimulatedMoneyBadge />}
                    <span className="text-xs font-medium text-fg underline">
                      {category.kind === 'trip_issue' ? 'Открыть обращение' : item.disputeId ? 'Открыть спор' : 'Открыть бронь'}
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          {list.data.total > ATTENTION_PAGE_SIZE && <Pager page={page} size={ATTENTION_PAGE_SIZE} total={list.data.total} onPage={setPage} />}
        </>
      )}
    </section>
  )
}
