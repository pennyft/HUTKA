import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderToStaticMarkup } from 'react-dom/server'
import { matchRoutes, MemoryRouter, Route, Routes, type RouteObject } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renterVerifiedRoutes } from '@/app/router/routes.renter'
import type { TripDetail } from '../types'

const routes: RouteObject[] = [{ path: '/app', children: renterVerifiedRoutes }]
const path = '/app/group-trips/trip1'
const trip: TripDetail = {
  id: 'trip1', organizerId: 'org', route: 'Минск – Брест', date: '2099-11-25', status: 'open', maxParticipants: 4,
  participantsCount: 1, full: false, joined: false, chatAvailable: false, createdAt: '2026-11-01T10:00:00Z',
  closedAt: null, cancelledAt: null,
  participants: [{ userId: 'org', displayName: 'Иван П.', ratingAvg: 4.9, organizer: true, joinedAt: '2026-11-01T10:00:00Z' }],
}

async function renderPage(url: string, detail?: TripDetail, meId = 'guest') {
  const route = matchRoutes(routes, url)?.at(-1)?.route
  if (typeof route?.lazy !== 'function') throw new Error(`Route not found: ${url}`)
  const { Component } = await route.lazy()
  if (!Component) throw new Error(`Component not found: ${url}`)
  const qc = new QueryClient()
  qc.setQueryData(['me'], { id: meId })
  if (detail) qc.setQueryData(['group-trips', 'detail', detail.id], detail)

  return renderToStaticMarkup(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path={`/app/${route.path}`} element={<Component />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('маршруты групповых поездок', () => {
  it('открывает форму на /new', async () => {
    const html = await renderPage('/app/group-trips/new')
    expect(html).toContain('Новая поездка')
    expect(html).toContain('Максимум участников')
  })

  it('показывает детали и возможность вступить, а чат скрывает до вступления', async () => {
    const html = await renderPage(path, trip)
    expect(html).toContain('Минск – Брест')
    expect(html).toContain('Иван П.')
    expect(html).toContain('Присоединиться')
    expect(html).not.toContain('aria-label="Чат поездки"')
    expect(html).not.toContain('Отменить поездку')
  })

  it('показывает организатору способы управления и чат', async () => {
    const html = await renderPage(path, { ...trip, joined: true, chatAvailable: true }, 'org')
    expect(html).toContain('Закрыть набор')
    expect(html).toContain('Отменить поездку')
    expect(html).toContain('aria-label="Чат поездки"')
    expect(html).not.toContain('Присоединиться')
  })

  it('оставляет участнику историю отменённой поездки с запрещённой отправкой', async () => {
    const html = await renderPage(path, { ...trip, joined: true, status: 'cancelled' })
    expect(html).toContain('aria-label="Чат поездки"')
    expect(html).toContain('История доступна для чтения')
    expect(html).not.toContain('aria-label="Отправить сообщение"')
  })
})
