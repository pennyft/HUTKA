import { canStartNow, noShowDeadline, type StartWindow } from '../status'
import type { TripInspection } from '../types'

export const TRIP_PHOTOS_MIN = 1
export const TRIP_PHOTOS_MAX = 20
export const MAX_DAMAGE_LENGTH = 1000
const MAX_ODOMETER_KM = 2_147_483_647

export interface InspectionDraft {
  odometerKm: string
  fuelOrChargePercent: string
  existingDamage: string
}

export type InspectionErrors = Partial<Record<keyof InspectionDraft, string>>

export function parseInspection(draft: InspectionDraft): { data: TripInspection } | { errors: InspectionErrors } {
  const odometer = draft.odometerKm.trim()
  const percent = draft.fuelOrChargePercent.trim()
  const odometerKm = Number(odometer)
  const fuelOrChargePercent = Number(percent)
  const existingDamage = draft.existingDamage.trim()
  const errors: InspectionErrors = {}
  if (!odometer) errors.odometerKm = 'Укажите пробег'
  else if (!/^\d+$/.test(odometer) || odometerKm > MAX_ODOMETER_KM) errors.odometerKm = 'Введите пробег целым числом в километрах'
  if (!percent) errors.fuelOrChargePercent = 'Укажите уровень топлива или заряда'
  else if (!/^\d+$/.test(percent) || fuelOrChargePercent > 100) errors.fuelOrChargePercent = 'Введите целое число от 0 до 100'
  if (draft.existingDamage.length > MAX_DAMAGE_LENGTH) errors.existingDamage = `Описание повреждений не длиннее ${MAX_DAMAGE_LENGTH} символов`
  if (Object.keys(errors).length > 0) return { errors }
  return { data: { odometerKm, fuelOrChargePercent, ...(existingDamage ? { existingDamage } : {}) } }
}

export type TripMode = 'start' | 'finish'

/** Подсказка под кнопкой «Начать поездку»: когда можно начать и до какого момента, иначе бронь отменится сама. */
export type StartHint = { kind: 'wait'; from: Date } | { kind: 'deadline'; until: Date } | { kind: 'unavailable' } | { kind: 'expired' }

export function startHint(b: StartWindow, now: Date): StartHint {
  const until = noShowDeadline(b)
  if (now >= until) return { kind: 'expired' }
  if (b.carUnavailableForStart) return { kind: 'unavailable' }
  if (!canStartNow(b, now)) return { kind: 'wait', from: new Date(b.startAvailableAt ?? b.plannedStartAt) }
  return { kind: 'deadline', until }
}

/** Можно ли отправить: загружено не меньше минимума, нет идущих загрузок. Фото с ошибкой отправке не мешают, они просто не попадут в список. */
export function canSubmitPhotos(uploaded: number, busy: boolean): boolean {
  return !busy && uploaded >= TRIP_PHOTOS_MIN && uploaded <= TRIP_PHOTOS_MAX
}
