import { http } from '@/api/http'
import type { Booking, TripInspection } from '../types'

export const tripApi = {
  /**
   * POST /bookings/{id}/start записывает показания, замечания и фото. Минимум 1 фото, не больше 20, каждая ссылка https до 1024 символов с разрешённого хоста
   * (иначе 400 «Недопустимая ссылка на фото»). Пустой массив бэк не принимает (@NotEmpty): в документе это указано неверно.
   * 409: бронь не подтверждена, машина недоступна или окно старта ещё не наступило либо истекло.
   */
  start: (id: string, photosBefore: string[], inspection: TripInspection) =>
    http.request<Booking>(`/bookings/${id}/start`, { method: 'POST', body: { photosBefore, ...inspection } }),

  /**
   * POST /bookings/{id}/finish записывает показания, фото и адрес возврата. Бэк сохраняет новое место стоянки и считает итог,
   * запускает списание и отправку PDF-договора на почту арендатора. 409, если поездка не идёт.
   */
  finish: (id: string, photosAfter: string[], returnAddress: string, { odometerKm, fuelOrChargePercent }: TripInspection) =>
    http.request<Booking>(`/bookings/${id}/finish`, { method: 'POST', body: { photosAfter, returnAddress, odometerKm, fuelOrChargePercent } }),

  markPickupReady: (id: string) => http.request<Booking>(`/bookings/${id}/pickup-ready`, { method: 'POST' }),

  reportPickupIssue: (id: string, description: string) =>
    http.request<Booking>(`/bookings/${id}/pickup-issue`, { method: 'POST', body: { description } }),
}
