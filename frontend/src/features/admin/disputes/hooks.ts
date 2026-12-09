import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { errorMessage } from '@/api/errors'
import { toast } from '@/shared/ui/toast'
import type { DisputeStatus } from '../bookings/types'
import { useAdminStore } from '../store'
import { disputesApi } from './api'
import { retryablePayments } from './logic'
import type { AdminDisputeDetail, BlockPartyBody, RefundBody, ResolveBody } from './types'

const useAuthed = () => useAdminStore((s) => s.status === 'authed')

export function useAdminDisputes(status: DisputeStatus, page: number) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'disputes', status, page], queryFn: ({ signal }) => disputesApi.list(status, page, signal), enabled: authed, placeholderData: keepPreviousData })
}

export function useAdminDispute(id: string) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'dispute', id], queryFn: ({ signal }) => disputesApi.get(id, signal), enabled: authed && !!id })
}

/** Решение по спору. Ошибки суммы (400) и «Спор уже решён» (409) приходят текстом бэка и показываются под формой и тостом. */
export function useResolveDispute(id: string) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (body: ResolveBody) => disputesApi.resolve(id, body),
    onSuccess: (detail) => {
      qc.setQueryData(['admin', 'dispute', id], detail)
      toast.success('Решение принято, обе стороны получат уведомление.')
    },
    onError: (e) => toast.error(errorMessage(e)),
    onSettled: () => {
      void qc.invalidateQueries({ queryKey: ['admin'] })
      void qc.invalidateQueries({ queryKey: ['nav', 'admin-queues'] })
    },
  })
}

/**
 * Общая часть действий по спору (возврат, повтор платежей, блокировка): карточка берётся из ответа, списки и счётчики очередей
 * обновляются, ошибки (400, 409) показываются текстом бэка. notify получает свежую карточку: платёж мог не пройти и при ответе 200.
 */
function useDisputeAction<V>(id: string, mutationFn: (v: V) => Promise<AdminDisputeDetail>, notify: (detail: AdminDisputeDetail) => void) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn,
    onSuccess: (detail) => {
      qc.setQueryData(['admin', 'dispute', id], detail)
      notify(detail)
    },
    onError: (e) => toast.error(errorMessage(e)),
    onSettled: () => {
      void qc.invalidateQueries({ queryKey: ['admin'] })
      void qc.invalidateQueries({ queryKey: ['nav', 'admin-queues'] })
    },
  })
}

/** Возврат арендатору. Платёж исполняется сразу после запроса: если шлюз отказал, запись остаётся failed и её можно повторить. */
export function useRefundDispute(id: string) {
  return useDisputeAction(id, (body: RefundBody) => disputesApi.refund(id, body), (detail) => {
    if (detail.payments.some((p) => p.kind === 'refund' && p.status === 'failed')) {
      toast.error('Возврат оформлен, но платёж не прошёл. Его можно повторить в блоке «Деньги».')
    } else {
      toast.success('Возврат оформлен.')
    }
  })
}

export function useRetryDisputePayments(id: string) {
  return useDisputeAction(id, () => disputesApi.retryPayments(id), (detail) => {
    if (retryablePayments(detail.payments).some((p) => p.status === 'failed')) {
      toast.error('Повтор не помог: платёж снова не прошёл. Причина указана в блоке «Деньги».')
    } else {
      toast.success('Платежи повторены.')
    }
  })
}

export function useBlockDisputeParty(id: string) {
  return useDisputeAction(id, (body: BlockPartyBody) => disputesApi.blockParty(id, body), () => toast.success('Пользователь заблокирован.'))
}
