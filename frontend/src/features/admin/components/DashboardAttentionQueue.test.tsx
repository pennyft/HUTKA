import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { DashboardAttentionItem, DashboardAttentionKind, DashboardQueues } from '../types'
import { DashboardAttentionQueue } from './DashboardAttentionQueue'

const empty: DashboardQueues = {
  licenseRequests: 0, carModeration: 0, openDisputes: 0, openTickets: 0, urgentOpenTickets: 0,
  overdueTrips: 0, failedRefunds: 0, tripIssues: 0,
}
const item: DashboardAttentionItem = {
  id: 'queue-item', bookingId: 'booking-id', disputeId: null, at: '2026-12-09T10:00:00Z',
  amount: null, currency: null, simulated: false,
}

function renderQueue(queues: DashboardQueues, kind: DashboardAttentionKind, row: DashboardAttentionItem) {
  const client = new QueryClient()
  client.setQueryData(['admin', 'dashboard', 'attention', kind, 0], { total: 1, items: [row] })
  return renderToStaticMarkup(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <DashboardAttentionQueue queues={queues} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('очередь дашборда', () => {
  it('выводит причину проблемы в поездке и ведёт в обращение', () => {
    const html = renderQueue({ ...empty, tripIssues: 1 }, 'trip_issue', { ...item, subject: 'Проблема в поездке · Поломка' })
    expect(html).toContain('href="/admin/tickets/queue-item"')
    expect(html).toContain('Проблема в поездке · Поломка')
    expect(html).toContain('Открыть обращение')
  })

  it('показывает первый непустой раздел и ведёт к спору по неудачному возврату', () => {
    const html = renderQueue({ ...empty, failedRefunds: 1 }, 'failed_refund', {
      ...item, disputeId: 'dispute-id', amount: 100, currency: 'BYN', simulated: true,
    })
    expect(html).toContain('href="/admin/disputes/dispute-id"')
    expect(html).toContain('Тестовая операция')
  })

  it('ведёт к брони из очереди просроченных поездок', () => {
    const html = renderQueue({ ...empty, overdueTrips: 1 }, 'overdue_trip', item)
    expect(html).toContain('href="/admin/bookings/booking-id"')
    expect(html).toContain('Плановый возврат')
  })
})
