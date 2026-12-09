import { formatMoney } from '@/shared/lib/format'
import { PAYMENT_KIND_LABEL, type PaymentKind } from '@/shared/lib/payments'
import type { DisputeDecision, DisputeStatus, PaymentStatus } from '../bookings/types'
import type { AdminActionType, AdminDisputeDetail, DisputeAction, DisputeParty, DisputePayment, RefundBody, ResolveBody } from './types'

export const DECISION_LABEL: Record<DisputeDecision, string> = { renter_favor: 'В пользу арендатора', partner_favor: 'В пользу партнёра' }

export const DISPUTE_TABS: { value: DisputeStatus; label: string }[] = [
  { value: 'open', label: 'Открытые' },
  { value: 'resolved', label: 'Решённые' },
]
export const parseDisputeTab = (v: string | null): DisputeStatus => (v === 'resolved' ? 'resolved' : 'open')

export const DISPUTE_EVENT_LABEL: Record<string, string> = {
  booking_created: 'Бронь создана',
  booking_confirmed: 'Подтверждена партнёром',
  trip_started: 'Поездка началась',
  dispute_opened: 'Спор открыт: возврат просрочен больше чем на 3 часа',
  trip_finished: 'Поездка завершена',
  dispute_resolved: 'Спор решён',
}
export const disputeEventLabel = (e: string): string => DISPUTE_EVENT_LABEL[e] ?? e

/** Предел суммы ущерба (DisputeRules.MAX_DAMAGE). */
export const MAX_DAMAGE = 99_999_999.99

/** Сумма из поля: «1500», «1500,5», «0.00». Не по формату (больше двух знаков, буквы, минус) даёт NaN. */
export function parseDamage(raw: string): number {
  const t = raw.trim()
  return /^\d+([.,]\d{1,2})?$/.test(t) ? Number(t.replace(',', '.')) : NaN
}

/**
 * Проверка решения как в DisputeRules: в пользу арендатора ущерб не признаётся (поле пустое или 0), в пользу партнёра сумма обязательна
 * (0,00 допустимо, например если партнёр прав по существу, но ущерба нет), не отрицательная, до двух знаков, не больше 99 999 999,99.
 */
export function resolveProblem(decision: DisputeDecision | '', raw: string): string | null {
  if (!decision) return 'Выберите, в чью пользу решение'
  const t = raw.trim()
  if (decision === 'renter_favor') {
    if (t === '') return null
    const n = parseDamage(t)
    return n === 0 ? null : 'При решении в пользу арендатора сумма ущерба должна быть пустой или нулевой'
  }
  if (t === '') return 'Укажите признанную сумму ущерба (можно 0,00)'
  if (t.startsWith('-')) return 'Сумма ущерба не может быть отрицательной'
  const n = parseDamage(t)
  if (Number.isNaN(n)) return 'Сумма: число не более чем с двумя знаками после запятой'
  if (n > MAX_DAMAGE) return 'Сумма ущерба слишком велика'
  return null
}

/** Тело запроса. renter_favor без суммы, partner_favor с числом. Вызывать после resolveProblem(...) === null. */
export function buildResolveBody(decision: DisputeDecision, raw: string): ResolveBody {
  return decision === 'renter_favor' ? { decision } : { decision, damageAmount: parseDamage(raw) }
}

// ---------------------------------------------------------------- деньги по спору

const PAYMENT_STATUS_BY_KIND: Record<PaymentKind, Record<PaymentStatus, string>> = {
  trip_charge: { pending: 'Ожидает списания', succeeded: 'Списан', failed: 'Не удалось списать' },
  damage_charge: { pending: 'Ожидает списания', succeeded: 'Списан', failed: 'Не удалось списать' },
  refund: { pending: 'Ожидает возврата', succeeded: 'Возвращён', failed: 'Не удалось вернуть' },
}
export const paymentStatusLabel = (kind: PaymentKind, status: PaymentStatus): string => PAYMENT_STATUS_BY_KIND[kind][status]

/** Столько раз платёж повторяет сам sweeper (PaymentRules, app.payments.max-attempts), дальше нужен ручной повтор. */
export const AUTO_RETRY_ATTEMPTS = 3
/** Платёж pending дольше этого срока считается зависшим и доступен для ручного повтора (как на бэке: 5 минут). */
export const STALE_PENDING_MS = 5 * 60 * 1000

/** Что можно повторить кнопкой «Повторить платёж»: failed и зависшие pending. now вынесен в параметр для тестов. */
export const isRetryable = (p: DisputePayment, now = Date.now()): boolean =>
  p.status === 'failed' || (p.status === 'pending' && now - Date.parse(p.updatedAt) > STALE_PENDING_MS)
export const retryablePayments = (payments: DisputePayment[], now = Date.now()): DisputePayment[] => payments.filter((p) => isRetryable(p, now))
export const needsManualRetry = (p: DisputePayment): boolean => p.status === 'failed' && p.attempts >= AUTO_RETRY_ATTEMPTS

/**
 * Доступность возврата. available: спор решён в пользу арендатора, за поездку списано, возврата ещё не было.
 * not_paid: решение верное, но списание за поездку ещё не прошло (возврат станет доступен после него).
 */
export type RefundAvailability = 'available' | 'not_renter_favor' | 'not_paid' | 'already'
export function refundAvailability(d: Pick<AdminDisputeDetail, 'status' | 'decision' | 'payments'>): RefundAvailability {
  if (d.status !== 'resolved' || d.decision !== 'renter_favor') return 'not_renter_favor'
  if (d.payments.some((p) => p.kind === 'refund')) return 'already'
  if (!d.payments.some((p) => p.kind === 'trip_charge' && p.status === 'succeeded')) return 'not_paid'
  return 'available'
}

/** Сумма возврата проверяется по исходному списанию и ограничению точности. */
export function refundProblem(raw: string, chargedAmount = MAX_DAMAGE): string | null {
  const t = raw.trim()
  if (t === '') return 'Укажите сумму возврата'
  if (t.startsWith('-')) return 'Сумма возврата должна быть больше нуля'
  const n = parseDamage(t)
  if (Number.isNaN(n)) return 'Сумма: число не более чем с двумя знаками после запятой'
  if (n <= 0) return 'Сумма возврата должна быть больше нуля'
  if (n > MAX_DAMAGE) return 'Сумма возврата слишком велика'
  if (n > chargedAmount) return 'Возврат не может превышать сумму списания за поездку'
  return null
}
export const buildRefundBody = (raw: string): RefundBody => ({ amount: parseDamage(raw) })

// ---------------------------------------------------------------- стороны и журнал

export const PARTY_LABEL: Record<DisputeParty, string> = { renter: 'Арендатор', partner: 'Партнёр' }
export const PARTY_GENITIVE: Record<DisputeParty, string> = { renter: 'арендатора', partner: 'партнёра' }

export const ACTION_LABEL: Record<AdminActionType, string> = {
  dispute_resolved: 'Вынесено решение',
  dispute_refund: 'Оформлен возврат',
  payments_retry: 'Повтор платежей',
  user_blocked: 'Блокировка',
}

/** Строка описания записи журнала. Неизвестные значения (новые виды платежей и решений) показываются как есть. */
export function actionSummary(a: DisputeAction, d: Pick<AdminDisputeDetail, 'renter' | 'partner'>): string {
  switch (a.action) {
    case 'dispute_resolved': {
      const decision = a.details && a.details in DECISION_LABEL ? DECISION_LABEL[a.details as DisputeDecision] : (a.details ?? '—')
      return a.details === 'partner_favor' && a.amount !== null ? `${decision}, ущерб ${formatMoney(a.amount)}` : decision
    }
    case 'dispute_refund':
      return a.amount !== null ? `Возврат ${formatMoney(a.amount)}` : 'Возврат'
    case 'payments_retry':
      return a.details ? a.details.split(',').map((k) => PAYMENT_KIND_LABEL[k as PaymentKind] ?? k).join(', ') : '—'
    case 'user_blocked': {
      const who = a.targetUserId === d.renter.id ? 'арендатор' : a.targetUserId === d.partner.id ? 'партнёр' : 'пользователь'
      return `Заблокирован ${who}. Причина: ${a.details ?? '—'}`
    }
    default:
      return a.details ?? '—'
  }
}
