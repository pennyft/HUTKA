import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useLocation } from 'react-router'
import { errorMessage } from '@/api/errors'
import { SUPPORT_LIST_QUERY_KEY } from '@/features/support/logic'
import { toast } from '@/shared/ui/toast'
import { aiApi, type AiChatBody } from './api'
import { MESSAGE_MAX, buildHistory, cabinetFor, entryId, pageContext } from './logic'
import { useAiStore } from './store'
import type { AiCabinet, AiTicketDraft, ChatEntry } from './types'

/**
 * Отправка сообщения помощнику. История берётся из хранилища на момент отправки (без нового вопроса), страница и
 * кабинет из адреса. Статусы unavailable и rate_limited бэк возвращает как обычный ответ (200), и в них всегда есть
 * черновик обращения, поэтому путь к поддержке не теряется. Сетевой сбой показывается репликой с кнопкой «Повторить».
 */
export function useAiSend() {
  const { pathname } = useLocation()
  const qc = useQueryClient()
  const mutation = useMutation({
    mutationFn: (body: AiChatBody) => aiApi.chat(body),
  })

  async function send(raw: string) {
    const message = raw.trim().slice(0, MESSAGE_MAX)
    if (!message || mutation.isPending) return
    const { add, entries } = useAiStore.getState()
    const cabinet = cabinetFor(pathname)
    // история фиксируется ДО добавления нового вопроса: бэк получает вопрос отдельным полем, а не дважды
    const history = buildHistory(entries)
    const promise = mutation.mutateAsync({ message, page: pageContext(pathname), cabinet, history })
    add({ id: entryId(), role: 'user', text: message, cabinet })
    try {
      const res = await promise
      add({
        id: entryId(),
        role: 'assistant',
        text: res.reply,
        cabinet,
        status: res.status,
        cars: res.cars?.length ? res.cars : undefined,
        createdTicket: res.createdTicket ?? undefined,
        ticketDraft: res.ticketDraft ?? undefined,
        emergency: res.emergency,
      })
      if (res.createdTicket) void qc.invalidateQueries({ queryKey: SUPPORT_LIST_QUERY_KEY })
    } catch (e) {
      add({ id: entryId(), role: 'assistant', text: `Не удалось получить ответ. ${errorMessage(e)}`, cabinet, failed: true, retryText: message })
    }
  }

  /** Повтор после сбоя: убираем сообщение о сбое и сам вопрос, чтобы отправка не задвоила его в истории. */
  function retry(failed: ChatEntry) {
    const { entries, remove } = useAiStore.getState()
    const index = entries.findIndex((e) => e.id === failed.id)
    const question = index > 0 ? entries[index - 1] : undefined
    remove(failed.id)
    if (question && question.role === 'user') remove(question.id)
    void send(failed.retryText ?? '')
  }

  return { send, retry, pending: mutation.isPending }
}

/** Отправка черновика AI как обычного обращения (POST /tickets). После успеха реплика запоминает id обращения. */
export function useSendTicketDraft(entryIdValue: string, cabinet: AiCabinet) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (draft: AiTicketDraft) => aiApi.createTicket(draft, cabinet),
    onSuccess: (ticket) => {
      useAiStore.getState().update(entryIdValue, { ticketSentId: ticket.id })
      void qc.invalidateQueries({ queryKey: SUPPORT_LIST_QUERY_KEY })
      toast.success('Обращение отправлено.')
    },
    onError: (e) => toast.error(errorMessage(e)),
  })
}
