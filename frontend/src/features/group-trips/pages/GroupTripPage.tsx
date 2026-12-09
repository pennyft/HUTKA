import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { ArrowLeft } from 'lucide-react'
import { ApiError, errorMessage } from '@/api/errors'
import { useMe } from '@/features/auth/hooks'
import { useNow } from '@/features/bookings/useNow'
import { Button } from '@/shared/ui/Button'
import { Skeleton } from '@/shared/ui/Skeleton'
import { TripChat } from '../components/TripChat'
import { formatRatingValue, formatTripDate, participantsText, STATUS_LABEL } from '../format'
import { useCancelTrip, useCloseTrip, useJoinTrip, useTrip } from '../hooks'
import { todayInMinsk, tripActions } from '../rules'
import type { TripDetail } from '../types'

const sectionClass = 'rounded-3xl border border-line bg-surface p-4 sm:p-5'

export default function GroupTripPage() {
  const { tripId = '' } = useParams()
  const trip = useTrip(tripId)
  const { data: me } = useMe()

  return (
    <div className="mx-auto max-w-3xl space-y-4 px-4 pb-10 pt-4">
      <Link to="/app/group-trips" className="inline-flex items-center gap-1.5 text-sm text-muted transition-colors hover:text-fg">
        <ArrowLeft className="size-4" aria-hidden /> Групповые поездки
      </Link>
      {trip.isPending ? (
        <div aria-label="Загрузка поездки" role="status" className="space-y-4">
          <Skeleton className="h-32 w-full rounded-3xl" />
          <Skeleton className="h-24 w-full rounded-3xl" />
        </div>
      ) : !trip.data || (trip.isError && trip.error instanceof ApiError && (trip.error.status === 403 || trip.error.status === 404)) ? (
        <section className={sectionClass} role="alert">
          <h1 className="text-lg font-bold text-fg">Не удалось загрузить поездку</h1>
          <p className="mt-1 text-sm text-muted">{errorMessage(trip.error)}</p>
          {!(trip.error instanceof ApiError && trip.error.status === 404) && (
            <Button type="button" variant="outline" onClick={() => void trip.refetch()} className="mt-4 sm:w-auto">Повторить</Button>
          )}
        </section>
      ) : (
        <TripDetails key={trip.data.id} trip={trip.data} meId={me?.id} />
      )}
    </div>
  )
}

function TripDetails({ trip, meId }: { trip: TripDetail; meId: string | undefined }) {
  const now = useNow(60_000)
  const today = todayInMinsk(now)
  const actions = tripActions(trip, meId, today)
  const upcoming = (trip.status === 'open' || trip.status === 'closed') && trip.date >= today
  const join = useJoinTrip()
  const close = useCloseTrip()
  const cancel = useCancelTrip()
  const [confirm, setConfirm] = useState<'close' | 'cancel' | null>(null)
  const pending = join.isPending || close.isPending || cancel.isPending
  const confirmClose = confirm === 'close' && actions.canClose
  const confirmCancel = confirm === 'cancel' && actions.canCancel

  return (
    <>
      <section className={sectionClass}>
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <span className="rounded-full border border-line px-2.5 py-1 text-fg">{STATUS_LABEL[trip.status]}</span>
          {trip.joined && <span className="rounded-full bg-accent px-2.5 py-1 font-medium text-accent-fg">Вы участвуете</span>}
        </div>
        <h1 className="mt-2 break-words text-2xl font-bold tracking-tight text-fg">{trip.route}</h1>
        <time dateTime={trip.date} className="mt-1 block text-sm text-muted">{formatTripDate(trip.date)}</time>
        {actions.canJoin && (
          <div className="mt-4">
            <p className="mb-3 text-sm text-muted">Машину для поездки можно забронировать отдельно в каталоге.</p>
            <Button type="button" variant="dark" loading={join.isPending} onClick={() => join.mutate(trip.id)} className="sm:w-auto">Присоединиться</Button>
          </div>
        )}
        {!trip.joined && trip.status === 'open' && trip.full && <p className="mt-3 text-sm text-muted">Свободных мест нет.</p>}
        {trip.joined && upcoming && (
          <Link to="/cars" className="mt-3 inline-block text-sm font-medium text-fg underline hover:opacity-80">Найти машину в каталоге</Link>
        )}
        {(actions.canClose || actions.canCancel) && (
          <div className="mt-4 flex flex-wrap gap-2">
            {actions.canClose && (
              <Button type="button" variant="outline" disabled={pending || confirmClose} onClick={() => setConfirm('close')} className="sm:w-auto">Закрыть набор</Button>
            )}
            {actions.canCancel && (
              <Button type="button" variant="outline" disabled={pending || confirmCancel} onClick={() => setConfirm('cancel')} className="sm:w-auto">Отменить поездку</Button>
            )}
          </div>
        )}
        {(confirmClose || confirmCancel) && (
          <div className="mt-4 rounded-2xl border border-line bg-surface-2 p-4">
            <p className="font-medium text-fg">{confirmClose ? 'Закрыть набор участников?' : 'Отменить групповую поездку?'}</p>
            <p className="mt-1 text-sm text-muted">
              {confirmClose ? 'Текущие участники получат уведомление и смогут дальше общаться в чате.' : 'Участники получат уведомление. Индивидуальные бронирования можно отменить в разделе «Мои брони».'}
            </p>
            <div className="mt-3 flex flex-wrap gap-2">
              <Button
                type="button"
                variant="dark"
                className="sm:w-auto"
                loading={pending}
                onClick={() => (confirmClose ? close : cancel).mutate(trip.id, { onSuccess: () => setConfirm(null) })}
              >
                {confirmClose ? 'Да, закрыть набор' : 'Да, отменить поездку'}
              </Button>
              <Button type="button" variant="outline" className="sm:w-auto" disabled={pending} onClick={() => setConfirm(null)}>Назад</Button>
            </div>
          </div>
        )}
      </section>

      <section className={sectionClass}>
        <h2 className="font-semibold text-fg">Участники · {participantsText(trip.participantsCount, trip.maxParticipants)}</h2>
        <ul className="mt-2 divide-y divide-line">
          {trip.participants.map((participant) => (
            <li key={participant.userId} className="flex flex-wrap items-baseline justify-between gap-x-2 py-2 text-sm">
              <p className="break-words text-fg">
                {participant.displayName || 'Участник'}
                {participant.organizer && <span className="ml-2 text-xs text-muted">Организатор</span>}
              </p>
              {participant.ratingAvg != null && <p className="text-xs text-muted">Рейтинг {formatRatingValue(participant.ratingAvg)}</p>}
            </li>
          ))}
        </ul>
      </section>

      {trip.joined && <TripChat tripId={trip.id} meId={meId} writable={trip.chatAvailable && actions.chatWritable} className="h-96" />}
    </>
  )
}
