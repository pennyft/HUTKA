import { describe, expect, it } from 'vitest'
import { actionSummary, buildRefundBody, buildResolveBody, disputeEventLabel, isRetryable, needsManualRetry, parseDamage, parseDisputeTab, paymentStatusLabel, refundAvailability, refundProblem, resolveProblem, retryablePayments } from './logic'
import type { DisputeAction, DisputePayment } from './types'

describe('сумма ущерба', () => {
  it('разбор: запятая и точка, до двух знаков', () => {
    expect(parseDamage('1500')).toBe(1500)
    expect(parseDamage('1500,5')).toBe(1500.5)
    expect(parseDamage(' 0.00 ')).toBe(0)
    expect(parseDamage('12,555')).toBeNaN()
    expect(parseDamage('-5')).toBeNaN()
    expect(parseDamage('abc')).toBeNaN()
  })
})

describe('правила решения как в DisputeRules', () => {
  it('решение обязательно', () => {
    expect(resolveProblem('', '')).toMatch(/в чью пользу/)
  })
  it('в пользу арендатора: сумма пустая или нулевая', () => {
    expect(resolveProblem('renter_favor', '')).toBeNull()
    expect(resolveProblem('renter_favor', '0,00')).toBeNull()
    expect(resolveProblem('renter_favor', '100')).toMatch(/пустой или нулевой/)
  })
  it('в пользу партнёра: сумма обязательна, 0,00 допустимо', () => {
    expect(resolveProblem('partner_favor', '')).toMatch(/Укажите/)
    expect(resolveProblem('partner_favor', '0,00')).toBeNull()
    expect(resolveProblem('partner_favor', '250,5')).toBeNull()
    expect(resolveProblem('partner_favor', '-1')).toMatch(/отрицательной/)
    expect(resolveProblem('partner_favor', '12,555')).toMatch(/два знака|двумя знаками/)
    expect(resolveProblem('partner_favor', '100000000')).toMatch(/велика/)
    expect(resolveProblem('partner_favor', '99999999,99')).toBeNull()
  })
  it('тело запроса', () => {
    expect(buildResolveBody('renter_favor', '')).toEqual({ decision: 'renter_favor' })
    expect(buildResolveBody('partner_favor', '1500,5')).toEqual({ decision: 'partner_favor', damageAmount: 1500.5 })
    expect(buildResolveBody('partner_favor', '0')).toEqual({ decision: 'partner_favor', damageAmount: 0 })
  })
})

describe('вкладки и события', () => {
  it('вкладка по умолчанию открытые', () => {
    expect(parseDisputeTab('resolved')).toBe('resolved')
    expect(parseDisputeTab('x')).toBe('open')
  })
  it('события спора', () => {
    expect(disputeEventLabel('dispute_opened')).toMatch(/3 часа/)
    expect(disputeEventLabel('что-то')).toBe('что-то')
  })
})


const pay = (over: Partial<DisputePayment> = {}): DisputePayment => ({
  id: 'p1', kind: 'trip_charge', status: 'succeeded', amount: 100, currency: 'BYN', attempts: 1, failureReason: null, simulated: false,
  createdAt: '2026-11-01T10:00:00Z', updatedAt: '2026-11-01T10:00:00Z', ...over,
})
const party = (id: string) => ({ id, name: null, email: null, phone: null, blocked: false })

describe('возврат', () => {
  it('разрешает возврат до полной суммы успешного списания', () => {
    expect(refundProblem('100,00', 100)).toBeNull()
    expect(refundProblem('100,01', 100)).toMatch(/сумм.*списания/)
  })

  it('сумма возврата: больше нуля, до двух знаков', () => {
    expect(refundProblem('')).toMatch(/Укажите/)
    expect(refundProblem('0')).toMatch(/больше нуля/)
    expect(refundProblem('-5')).toMatch(/больше нуля/)
    expect(refundProblem('12,555')).toMatch(/двумя знаками/)
    expect(refundProblem('100000000')).toMatch(/велика/)
    expect(refundProblem('99,5')).toBeNull()
    expect(buildRefundBody('99,5')).toEqual({ amount: 99.5 })
  })
  it('доступность: только решённый в пользу арендатора, после списания, один раз', () => {
    const base = { status: 'resolved' as const, decision: 'renter_favor' as const }
    expect(refundAvailability({ ...base, payments: [pay()] })).toBe('available')
    expect(refundAvailability({ ...base, payments: [] })).toBe('not_paid')
    expect(refundAvailability({ ...base, payments: [pay({ status: 'failed' })] })).toBe('not_paid')
    expect(refundAvailability({ ...base, payments: [pay(), pay({ id: 'p2', kind: 'refund', amount: -50 })] })).toBe('already')
    expect(refundAvailability({ status: 'open', decision: null, payments: [pay()] })).toBe('not_renter_favor')
    expect(refundAvailability({ status: 'resolved', decision: 'partner_favor', payments: [pay()] })).toBe('not_renter_favor')
  })
})

describe('повтор платежей', () => {
  const now = Date.parse('2026-11-01T10:10:00Z')
  it('failed повторяем всегда, pending только зависший дольше 5 минут, succeeded никогда', () => {
    expect(isRetryable(pay({ status: 'failed' }), now)).toBe(true)
    expect(isRetryable(pay({ status: 'pending', updatedAt: '2026-11-01T10:07:00Z' }), now)).toBe(false)
    expect(isRetryable(pay({ status: 'pending', updatedAt: '2026-11-01T10:04:00Z' }), now)).toBe(true)
    expect(isRetryable(pay(), now)).toBe(false)
    expect(retryablePayments([pay(), pay({ id: 'p2', status: 'failed' })], now).map((p) => p.id)).toEqual(['p2'])
  })
  it('ручной повтор нужен, когда автоповторы закончились', () => {
    expect(needsManualRetry(pay({ status: 'failed', attempts: 3 }))).toBe(true)
    expect(needsManualRetry(pay({ status: 'failed', attempts: 1 }))).toBe(false)
  })
  it('подписи статусов зависят от вида платежа', () => {
    expect(paymentStatusLabel('trip_charge', 'succeeded')).toBe('Списан')
    expect(paymentStatusLabel('refund', 'succeeded')).toBe('Возвращён')
  })
})

describe('журнал действий', () => {
  const d = { renter: party('r1'), partner: party('p1') }
  const act = (over: Partial<DisputeAction>): DisputeAction => ({
    id: 'a1', action: 'dispute_resolved', adminId: 'x', adminName: 'Админ', targetUserId: null, amount: null, details: null, createdAt: '2026-11-01T10:00:00Z', ...over,
  })
  it('решение с ущербом', () => {
    expect(actionSummary(act({ details: 'partner_favor', amount: 250.5 }), d)).toMatch(/^В пользу партнёра, ущерб .*250,50/)
    expect(actionSummary(act({ details: 'renter_favor', amount: 0 }), d)).toBe('В пользу арендатора')
  })
  it('возврат и повтор платежей', () => {
    expect(actionSummary(act({ action: 'dispute_refund', amount: 40 }), d)).toMatch(/Возврат .*40/)
    expect(actionSummary(act({ action: 'payments_retry', details: 'trip_charge,damage_charge' }), d)).toBe('Списание за поездку, Списание ущерба')
  })
  it('блокировка: кто именно заблокирован определяется по id стороны', () => {
    expect(actionSummary(act({ action: 'user_blocked', targetUserId: 'r1', details: 'мошенничество' }), d)).toBe('Заблокирован арендатор. Причина: мошенничество')
    expect(actionSummary(act({ action: 'user_blocked', targetUserId: 'p1', details: 'x' }), d)).toMatch(/партнёр/)
    expect(actionSummary(act({ action: 'user_blocked', targetUserId: 'zzz', details: 'x' }), d)).toMatch(/пользователь/)
  })
})
