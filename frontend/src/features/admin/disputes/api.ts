import { adminHttp } from '@/api/adminHttp'
import { ADMIN_PAGE_SIZE } from '../api'
import type { DisputeStatus } from '../bookings/types'
import type { AdminPage } from '../types'
import type { AdminDisputeDetail, AdminDisputeSummary, BlockPartyBody, RefundBody, ResolveBody } from './types'

export const disputesApi = {
  /** GET /admin/disputes?status=open|resolved: открытые старые первыми, решённые новые первыми. Споры создаёт система при просрочке возврата больше 3 часов. */
  list: (status: DisputeStatus, page: number, signal?: AbortSignal) =>
    adminHttp.request<AdminPage<AdminDisputeSummary>>('/admin/disputes', { query: { status, page, size: ADMIN_PAGE_SIZE }, signal }),
  get: (id: string, signal?: AbortSignal) => adminHttp.request<AdminDisputeDetail>(`/admin/disputes/${id}`, { signal }),
  /**
   * POST /admin/disputes/{id}/resolve {decision, damageAmount}. 400 с текстом, если сумма не по правилам; 409 «Спор уже решён».
   * После решения машина возвращается из under_review в оборот при любом исходе, обе стороны получают dispute_resolved, статус брони не меняется.
   */
  resolve: (id: string, body: ResolveBody) => adminHttp.request<AdminDisputeDetail>(`/admin/disputes/${id}/resolve`, { method: 'POST', body }),
  /**
   * POST /admin/disputes/{id}/refund {amount}. Только по спору, решённому в пользу арендатора, после списания за поездку; один возврат на бронь.
   * 400 с текстом (сумма, «не больше доли партнёра»), 409 (поездка не оплачена, возврат уже оформлен, спор не решён в пользу арендатора).
   */
  refund: (id: string, body: RefundBody) => adminHttp.request<AdminDisputeDetail>(`/admin/disputes/${id}/refund`, { method: 'POST', body }),
  /** POST /admin/disputes/{id}/payments/retry (без тела): ручной повтор платежей брони в статусе failed или зависших pending. 409, если повторять нечего. */
  retryPayments: (id: string) => adminHttp.request<AdminDisputeDetail>(`/admin/disputes/${id}/payments/retry`, { method: 'POST' }),
  /** POST /admin/disputes/{id}/block {party, reason}: блокирует арендатора или партнёра спора. 409 «Пользователь уже заблокирован». */
  blockParty: (id: string, body: BlockPartyBody) => adminHttp.request<AdminDisputeDetail>(`/admin/disputes/${id}/block`, { method: 'POST', body }),
}
