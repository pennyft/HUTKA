import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { errorMessage, requestFieldErrors } from '@/api/errors'
import { TextAreaField } from '@/features/support/components/FormFields'
import { PhotoPicker } from '@/shared/photos/PhotoPicker'
import { usePhotoUploader } from '@/shared/photos/usePhotoUploader'
import { Button } from '@/shared/ui/Button'
import { TextField } from '@/shared/ui/fields'
import { toast } from '@/shared/ui/toast'
import { formatMoment } from '../period'
import { inPickupWindow, type BookingPhase } from '../status'
import type { Booking, TripInspection } from '../types'
import { tripApi } from './api'
import { canSubmitPhotos, MAX_DAMAGE_LENGTH, parseInspection, startHint, TRIP_PHOTOS_MAX, TRIP_PHOTOS_MIN, type InspectionDraft, type TripMode } from './logic'

interface Props {
  booking: Booking
  phase: BookingPhase
  now: Date
  /** Ошибка действия показывается в общем блоке экрана брони (там же, где ошибка отмены). */
  onError: (message: string | null) => void
}

const COPY: Record<TripMode, { open: string; title: string; text: string; submit: string; done: string }> = {
  start: {
    open: 'Начать поездку',
    title: 'Чек-лист получения машины',
    text: 'Сфотографируйте кузов со всех сторон. Если заметили повреждения, опишите и снимите их крупным планом.',
    submit: 'Начать поездку',
    done: 'Поездка началась. Хорошей дороги!',
  },
  finish: {
    open: 'Завершить поездку',
    title: 'Чек-лист возврата машины',
    text: 'Сфотографируйте кузов со всех сторон. Оставьте машину на разрешённой стоянке и укажите её адрес.',
    submit: 'Завершить поездку',
    done: 'Поездка завершена. Адрес стоянки сохранён.',
  },
}

const inspectionFields = ['odometerKm', 'fuelOrChargePercent', 'existingDamage', 'returnAddress', 'photosBefore', 'photosAfter'] as const

/**
 * B10 и B11. Кнопки «Начать поездку» (бронь подтверждена, время пришло) и «Завершить поездку» (поездка идёт)
 * и панель с загрузкой фото. Фото сразу уходят в хранилище, в API отправляются только ссылки. После успеха ответ бэка
 * кладётся в кэш брони, остальные списки перечитываются. Рендерится внутри строки кнопок экрана брони.
 */
export function TripActions({ booking, phase, now, onError }: Props) {
  const [mode, setMode] = useState<TripMode | null>(null)
  const mode0 = phase === 'confirmed' ? 'start' : phase === 'active' ? 'finish' : null
  if (!mode0) return null
  const hint = phase === 'confirmed' ? startHint(booking, now) : null
  const canOpen = phase === 'active' || hint?.kind === 'deadline'
  const early = mode0 === 'start' && now.getTime() < Date.parse(booking.plannedStartAt)

  return (
    <>
      {mode === null ? (
        <div className="w-full sm:w-auto">
          <Button
            variant="dark"
            disabled={!canOpen}
            className="sm:w-auto"
            onClick={() => {
              onError(null)
              setMode(mode0)
            }}
          >
            {COPY[mode0].open}
          </Button>
        </div>
      ) : (
        <TripPanel key={mode} booking={booking} mode={mode} canSubmit={canOpen} early={early}
          onClose={() => setMode(null)} onError={onError} />
      )}
      {mode === null && (inPickupWindow(booking, now) || booking.pickupIssueReportedAt) && phase === 'confirmed' && (
        <PickupIssue booking={booking} onError={onError} />
      )}
    </>
  )
}

function TripPanel({ booking, mode, canSubmit, early, onClose, onError }: {
  booking: Booking; mode: TripMode; canSubmit: boolean; early: boolean; onClose: () => void; onError: Props['onError']
}) {
  const qc = useQueryClient()
  const uploader = usePhotoUploader('bookings', TRIP_PHOTOS_MAX)
  const [draft, setDraft] = useState<InspectionDraft>({ odometerKm: '', fuelOrChargePercent: '', existingDamage: '' })
  const [address, setAddress] = useState(booking.pickupAddress ?? '')
  const [addressTouched, setAddressTouched] = useState(false)
  const [checked, setChecked] = useState(false)
  const [serverErrors, setServerErrors] = useState<Partial<Record<(typeof inspectionFields)[number], string>>>({})
  const addressError = !address.trim() ? 'Укажите адрес стоянки' : address.trim().length > 255 ? 'Не больше 255 символов' : undefined
  const inspection = parseInspection(draft)
  const errors = checked && 'errors' in inspection ? inspection.errors : {}
  const photosOk = canSubmitPhotos(uploader.urls.length, uploader.busy)
  const photosError = checked && !uploader.busy && !photosOk ? 'Добавьте хотя бы одно фото кузова' : undefined
  const copy = COPY[mode]
  const submit = useMutation({
    mutationFn: (data: TripInspection) => mode === 'start'
      ? tripApi.start(booking.id, uploader.urls, data)
      : tripApi.finish(booking.id, uploader.urls, address.trim(), data),
    onSuccess: (updated) => {
      qc.setQueryData(['bookings', 'detail', booking.id], updated)
      for (const key of ['bookings', 'car', 'cars', 'nav', 'ratings', 'favorites', 'pdd', 'dashboard']) {
        void qc.invalidateQueries({ queryKey: [key] })
      }
      void qc.invalidateQueries({ queryKey: ['home', 'pdd'] })
      toast.success(copy.done)
      onClose()
    },
    onError: (e) => {
      const fields = requestFieldErrors(e, inspectionFields)
      setServerErrors(fields)
      if (!Object.keys(fields).length) onError(errorMessage(e))
      void qc.invalidateQueries({ queryKey: ['bookings', 'detail', booking.id] })
    },
  })

  function changeField(field: keyof InspectionDraft, value: string) {
    setDraft((current) => ({ ...current, [field]: value }))
    setServerErrors((current) => ({ ...current, [field]: undefined }))
  }

  function submitChecklist(e: FormEvent) {
    e.preventDefault()
    if (!canSubmit || submit.isPending || uploader.busy) return
    setChecked(true)
    setAddressTouched(true)
    if ('errors' in inspection || !photosOk || (mode === 'finish' && addressError)) return
    onError(null)
    setServerErrors({})
    submit.mutate(inspection.data)
  }

  return (
    <form onSubmit={submitChecklist} noValidate className="w-full rounded-2xl border border-line bg-surface-2 p-4">
      <h3 className="font-semibold text-fg">{copy.title}</h3>
      <p className="mt-1 text-sm text-muted">{copy.text}</p>
      {early && <p className="mt-1 text-sm text-muted">Оплата начнётся с фактического старта. Время возврата {formatMoment(booking.plannedEndAt)}.</p>}
      <fieldset disabled={submit.isPending} className="mt-3 space-y-3">
        <div className="grid gap-3 sm:grid-cols-2">
          <TextField label="Пробег по одометру, км" value={draft.odometerKm} required inputMode="numeric" onChange={(e) => changeField('odometerKm', e.target.value)}
            hint="Например, 82750" error={errors.odometerKm ?? serverErrors.odometerKm} />
          <TextField label="Топливо или заряд, %" value={draft.fuelOrChargePercent} required inputMode="numeric" onChange={(e) => changeField('fuelOrChargePercent', e.target.value)}
            hint="От 0 до 100. Например, 75." error={errors.fuelOrChargePercent ?? serverErrors.fuelOrChargePercent} />
        </div>
        {mode === 'start' ? (
          <TextAreaField label="Повреждения при получении (необязательно)" value={draft.existingDamage} rows={3} onChange={(e) => changeField('existingDamage', e.target.value)}
            hint={`Например, царапина на переднем бампере. До ${MAX_DAMAGE_LENGTH} символов. Запись увидят арендатор и владелец машины.`} error={errors.existingDamage ?? serverErrors.existingDamage} />
        ) : (
          <TextField label="Адрес стоянки" value={address} required onChange={(e) => {
            setAddress(e.target.value)
            setServerErrors((current) => ({ ...current, returnAddress: undefined }))
          }} onBlur={() => setAddressTouched(true)}
            hint="Укажите фактический адрес. Например, Минск, пр. Независимости, 1." error={(addressTouched ? addressError : undefined) ?? serverErrors.returnAddress} />
        )}
        <PhotoPicker uploader={uploader} label="Фото кузова" min={TRIP_PHOTOS_MIN} max={TRIP_PHOTOS_MAX} capture
          hint="Фото загружаются сразу после выбора." error={photosError ?? (mode === 'start' ? serverErrors.photosBefore : serverErrors.photosAfter)} />
      </fieldset>
      <div className="mt-4 grid grid-cols-2 gap-3">
        <Button type="submit" variant="dark" loading={submit.isPending} disabled={!canSubmit || uploader.busy}>
          {copy.submit}
        </Button>
        <Button type="button" variant="outline" disabled={submit.isPending} onClick={onClose}>
          Отмена
        </Button>
      </div>
      {uploader.busy && <p className="mt-2 text-xs text-muted">Дождитесь окончания загрузки фото.</p>}
    </form>
  )
}

function PickupIssue({ booking, onError }: Pick<Props, 'booking' | 'onError'>) {
  const [open, setOpen] = useState(false)
  const [description, setDescription] = useState('')
  const [checked, setChecked] = useState(false)
  const descriptionError = !description.trim() ? 'Опишите проблему с выдачей' : description.trim().length > 500 ? 'Не больше 500 символов' : undefined
  const qc = useQueryClient()
  const report = useMutation({
    mutationFn: () => tripApi.reportPickupIssue(booking.id, description.trim()),
    onSuccess: (updated) => {
      qc.setQueryData(['bookings', 'detail', booking.id], updated)
      setOpen(false)
      toast.success('Сообщение передано в поддержку.')
    },
    onError: (e) => onError(errorMessage(e)),
  })

  if (booking.pickupIssueReportedAt) return <p className="w-full text-sm text-muted">Поддержка получила сообщение о проблеме с выдачей машины.</p>
  if (!open) return <Button variant="outline" className="sm:w-auto" onClick={() => setOpen(true)}>Не могу получить машину</Button>

  return (
    <div className="w-full space-y-3 rounded-2xl border border-line bg-surface-2 p-4">
      <TextField label="Что мешает получить машину" value={description} hint="До 500 символов." error={checked ? descriptionError : undefined} onChange={(e) => setDescription(e.target.value)} />
      <div className="flex flex-wrap gap-3">
        <Button variant="dark" className="sm:w-auto" loading={report.isPending}
          onClick={() => {
            setChecked(true)
            if (descriptionError) return
            onError(null)
            report.mutate()
          }}>
          Сообщить в поддержку
        </Button>
        <Button variant="outline" className="sm:w-auto" disabled={report.isPending} onClick={() => setOpen(false)}>Закрыть</Button>
      </div>
    </div>
  )
}
