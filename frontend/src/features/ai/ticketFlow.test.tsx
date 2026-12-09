import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { aiApi } from './api'
import { AiMessage } from './components/AiMessage'
import { useAiSend } from './hooks'
import { useAiStore } from './store'

afterEach(() => {
  useAiStore.getState().reset(null)
  vi.restoreAllMocks()
})

describe('обращения помощника', () => {
  it('обновляет список после автоматической эскалации и сохраняет кабинет обращения', async () => {
    vi.spyOn(aiApi, 'chat').mockResolvedValue({
      status: 'ok', reply: 'Обращение создано', createdTicket: { id: 't1', priority: 'urgent' },
      ticketDraft: null, cars: null, emergency: false,
    })
    const qc = new QueryClient()
    const listKey = ['support', 'list', 'partner', 'all']
    qc.setQueryData(listKey, { items: [], total: 0 })
    const captureSend = vi.fn<(send: ReturnType<typeof useAiSend>['send']) => void>()

    function Composer() {
      captureSend(useAiSend().send)
      return null
    }

    renderToStaticMarkup(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/partner/cars']}><Composer /></MemoryRouter>
      </QueryClientProvider>,
    )
    const [send] = captureSend.mock.lastCall ?? []
    if (!send) throw new Error('Помощник не отрисован')
    await send('Нужна помощь')

    expect(qc.getQueryState(listKey)?.isInvalidated).toBe(true)
    const entry = useAiStore.getState().entries.find((message) => message.role === 'assistant')
    if (!entry) throw new Error('Нет ответа помощника')

    const html = renderToStaticMarkup(
      <MemoryRouter initialEntries={['/app']}>
        <AiMessage entry={entry} onRetry={() => {}} onNavigate={() => {}} />
      </MemoryRouter>,
    )
    expect(html).toContain('href="/partner/support/t1"')
  })
})
