import type { BookingStatus } from '@/features/bookings/types'
import type { CarStatus } from '@/features/partner/types'
import type { PaymentKind } from '@/shared/lib/payments'
import type { DisputeDecision, DisputeStatus, PaymentStatus } from '../bookings/types'

/** adminapi/dto/AdminDisputeSummary.java: очередь споров и история решений. decision, damageAmount, resolvedAt только у решённых. */
export interface AdminDisputeSummary {
  id: string
  bookingId: string
  status: DisputeStatus
  decision: DisputeDecision | null
  damageAmount: number | null
  createdAt: string
  resolvedAt: string | null
  carId: string
  car: string | null
  renterName: string | null
  partnerName: string | null
  bookingStatus: BookingStatus
  plannedEndAt: string
}

/** Сторона спора. blocked: уже заблокирована администратором (кнопку блокировки не показываем). */
interface Party {
  id: string
  name: string | null
  email: string | null
  phone: string | null
  blocked: boolean
}

/** Вид платёжной операции по брони. У refund сумма отрицательная (возврат арендатору). */
/** AdminDisputeDetailResponse.PaymentItem: деньги по брони спора. failed при attempts >= 3 значит «автоповторы закончились». */
export interface DisputePayment {
  id: string
  kind: PaymentKind
  status: PaymentStatus
  amount: number
  currency: string
  attempts: number
  failureReason: string | null
  createdAt: string
  updatedAt: string
  simulated: boolean
}

export type AdminActionType = 'dispute_resolved' | 'dispute_refund' | 'payments_retry' | 'user_blocked'

/**
 * AdminDisputeDetailResponse.ActionItem: журнал действий администраторов по спору, новые первыми.
 * details: решение (dispute_resolved), виды повторённых платежей через запятую (payments_retry), причина (user_blocked).
 * adminName может быть null.
 */
export interface DisputeAction {
  id: string
  action: AdminActionType
  adminId: string
  adminName: string | null
  targetUserId: string | null
  amount: number | null
  details: string | null
  createdAt: string
}

/** Кого из сторон спора блокируем. */
export type DisputeParty = 'renter' | 'partner'

/** adminapi/dto/AdminDisputeDetailResponse.java. */
export interface AdminDisputeDetail {
  id: string
  status: DisputeStatus
  decision: DisputeDecision | null
  damageAmount: number | null
  createdAt: string
  resolvedAt: string | null
  resolvedByAdminId: string | null
  renter: Party
  partner: Party
  car: { id: string; make: string; model: string; plateNumber: string; status: CarStatus }
  booking: {
    id: string
    status: BookingStatus
    plannedStartAt: string
    plannedEndAt: string
    actualStartAt: string | null
    actualEndAt: string | null
    escalatedAt: string | null
    photosBefore: string[]
    photosAfter: string[]
    pricePerHour: number | null
    priceEstimate: number | null
    finalPrice: number | null
    discountAmount: number | null
    overdueHours: number | null
    declineReason: string | null
  }
  timeline: { event: string; at: string }[]
  payments: DisputePayment[]
  paymentSimulationEnabled: boolean
  actions: DisputeAction[]
}

export interface ResolveBody {
  decision: DisputeDecision
  /** Обязательна при partner_favor (0.00 допустимо), при renter_favor не передаётся. */
  damageAmount?: number
}

export interface RefundBody {
  /** Больше нуля, до двух знаков и в пределах исходного списания за поездку. */
  amount: number
}

export interface BlockPartyBody {
  party: DisputeParty
  /** Обязательна, до 500 символов. */
  reason: string
}
