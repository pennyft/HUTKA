import type { Booking, TripInspection } from '../types'
import { PhotoGrid } from './PhotoGrid'

const integer = new Intl.NumberFormat('ru-RU')

type Records = Pick<Booking, 'pickupInspection' | 'returnInspection' | 'photosBefore' | 'photosAfter' | 'returnAddress'>

export function InspectionRecords({ booking }: { booking: Records }) {
  const { pickupInspection, returnInspection, photosBefore, photosAfter, returnAddress } = booking
  if (!pickupInspection && !returnInspection && photosBefore.length === 0 && photosAfter.length === 0) return null

  return (
    <section className="space-y-4 rounded-3xl border border-line bg-surface p-5">
      <h2 className="text-base font-semibold text-fg">Осмотр машины</h2>
      {(pickupInspection || photosBefore.length > 0) && (
        <InspectionRecord title="При получении" data={pickupInspection} photos={photosBefore} showDamage />
      )}
      {(returnInspection || photosAfter.length > 0) && (
        <InspectionRecord title="При возврате" data={returnInspection} photos={photosAfter} address={returnAddress} />
      )}
    </section>
  )
}

function InspectionRecord({ title, data, photos, address, showDamage }: {
  title: string
  data?: TripInspection | null
  photos: string[]
  address?: string | null
  showDamage?: boolean
}) {
  return (
    <div className="space-y-3 rounded-2xl border border-line p-4">
      <h3 className="text-sm font-semibold text-fg">{title}</h3>
      {(data || address) && (
        <dl className="grid gap-3 text-sm sm:grid-cols-2">
          {data && (
            <>
              <div>
                <dt className="text-muted">Пробег</dt>
                <dd className="font-medium text-fg">{integer.format(data.odometerKm)} км</dd>
              </div>
              <div>
                <dt className="text-muted">Топливо или заряд</dt>
                <dd className="font-medium text-fg">{data.fuelOrChargePercent}%</dd>
              </div>
              {showDamage && (
                <div className="min-w-0 sm:col-span-2">
                  <dt className="text-muted">Повреждения при получении</dt>
                  <dd className="whitespace-pre-wrap break-words text-fg">{data.existingDamage || 'Не указаны'}</dd>
                </div>
              )}
            </>
          )}
          {address && (
            <div className="min-w-0 sm:col-span-2">
              <dt className="text-muted">Адрес стоянки</dt>
              <dd className="break-words text-fg">{address}</dd>
            </div>
          )}
        </dl>
      )}
      <PhotoGrid title="Фото кузова" urls={photos} />
    </div>
  )
}
