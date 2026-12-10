import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { errorMessage } from '@/api/errors'
import { Button } from '@/shared/ui/Button'
import { toast } from '@/shared/ui/toast'
import { bookingsApi } from '../api'
import { formatMoment } from '../period'
import type { Booking } from '../types'

export function ExtendTrip({ booking, now }: { booking: Booking; now: Date }) {
  const [confirm, setConfirm] = useState(false)
  const qc = useQueryClient()
  const extend = useMutation({
    mutationFn: () => bookingsApi.extend(booking.id, booking.plannedEndAt),
    onSuccess: (updated) => {
      qc.setQueryData(['bookings', 'detail', booking.id], updated)
      for (const key of ['bookings', 'partner', 'cars', 'car', 'nav', 'admin']) {
        void qc.invalidateQueries({ queryKey: [key] })
      }
      setConfirm(false)
      toast.success('Время возврата обновлено.')
    },
  })
  const plannedEnd = Date.parse(booking.plannedEndAt)
  if (booking.status !== 'active' || now.getTime() >= plannedEnd) return null

  return (
    <div className="mt-4 space-y-2">
      {confirm ? (
        <>
          <p className="text-sm text-muted">
            Новое время возврата — {formatMoment(new Date(plannedEnd + 30 * 60_000).toISOString())}.
            Оплата рассчитывается по фактической длительности поездки.
          </p>
          {extend.isError && <p className="text-sm text-danger" role="alert">{errorMessage(extend.error)}</p>}
          <div className="flex flex-wrap gap-2">
            <Button className="sm:w-auto" loading={extend.isPending} onClick={() => extend.mutate()}>Подтвердить продление</Button>
            <Button variant="outline" className="sm:w-auto" disabled={extend.isPending} onClick={() => {
              extend.reset()
              setConfirm(false)
            }}>Отмена</Button>
          </div>
        </>
      ) : (
        <Button variant="outline" className="sm:w-auto" onClick={() => setConfirm(true)}>Продлить на 30 минут</Button>
      )}
    </div>
  )
}
