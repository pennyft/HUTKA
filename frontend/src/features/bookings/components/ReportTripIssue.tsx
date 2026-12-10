import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router'
import { errorMessage } from '@/api/errors'
import { http } from '@/api/http'
import { SelectField, TextAreaField } from '@/features/support/components/FormFields'
import { SUPPORT_LIST_QUERY_KEY } from '@/features/support/logic'
import { PhotoPicker } from '@/shared/photos/PhotoPicker'
import { usePhotoUploader } from '@/shared/photos/usePhotoUploader'
import { Button } from '@/shared/ui/Button'

const REASONS = {
  breakdown: 'Поломка',
  damage: 'Повреждение или ДТП',
  access: 'Проблема с доступом',
  other: 'Другое',
}
const MAX_PHOTOS = 5
const MAX_DESCRIPTION = 1000
type Result = { ticketId: string; created: boolean }

export function ReportTripIssue({ bookingId, active }: { bookingId: string; active: boolean }) {
  const [open, setOpen] = useState(false)
  const [result, setResult] = useState<Result | null>(null)
  if (result) {
    return (
      <p className="mt-4 text-sm text-fg" role="status">
        {result.created ? 'Обращение отправлено. ' : 'По этой поездке уже есть открытое обращение. '}
        <Link className="underline" to={`/app/support/${result.ticketId}`}>Открыть переписку</Link>
      </p>
    )
  }
  if (open) return <IssueForm bookingId={bookingId} active={active} onClose={() => setOpen(false)} onResult={setResult} />
  if (!active) return null
  return (
    <Button variant="outline" className="mt-4 sm:w-auto" onClick={() => setOpen(true)}>
      Проблема с машиной
    </Button>
  )
}

function IssueForm({ bookingId, active, onClose, onResult }: {
  bookingId: string; active: boolean; onClose: () => void; onResult: (result: Result) => void
}) {
  const [reason, setReason] = useState('')
  const [description, setDescription] = useState('')
  const [attempted, setAttempted] = useState(false)
  const uploader = usePhotoUploader('bookings', MAX_PHOTOS)
  const qc = useQueryClient()
  const send = useMutation({
    mutationFn: () => http.request<Result>(`/bookings/${bookingId}/trip-issue`, {
      method: 'POST',
      body: { reason, description: description.trim(), photos: uploader.urls },
    }),
    onSuccess: (response) => {
      void qc.invalidateQueries({ queryKey: SUPPORT_LIST_QUERY_KEY })
      void qc.invalidateQueries({ queryKey: ['admin'] })
      onResult(response)
    },
  })
  const descriptionError = !description.trim() ? 'Опишите, что случилось' : undefined

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setAttempted(true)
    if (!active || !reason || descriptionError || uploader.busy || uploader.failed || send.isPending) return
    send.mutate()
  }

  return (
    <form onSubmit={submit} className="mt-4 space-y-3 rounded-2xl border border-line bg-surface-2 p-4">
      <h3 className="font-semibold text-fg">Проблема с машиной</h3>
      <fieldset disabled={send.isPending} className="space-y-3">
        <SelectField label="Причина" value={reason} onChange={(event) => setReason(event.target.value)}
          error={attempted && !reason ? 'Выберите причину' : undefined}>
          <option value="">Выберите причину</option>
          {Object.entries(REASONS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>
        <TextAreaField label="Что случилось" value={description} onChange={(event) => setDescription(event.target.value)}
          rows={3} maxLength={MAX_DESCRIPTION} placeholder="Например, машина не заводится после остановки"
          error={attempted ? descriptionError : undefined} />
        <PhotoPicker label="Фото, если есть" uploader={uploader} min={0} max={MAX_PHOTOS} />
      </fieldset>
      {!active && <p className="text-sm text-muted">Поездка завершена. Новое обращение можно создать в разделе «Поддержка».</p>}
      {send.isError && <p role="alert" className="text-sm text-danger">{errorMessage(send.error)}</p>}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" className="sm:w-auto" loading={send.isPending} disabled={!active || uploader.busy || uploader.failed}>
          Отправить в поддержку
        </Button>
        <Button type="button" variant="outline" className="sm:w-auto" disabled={send.isPending} onClick={onClose}>Отмена</Button>
      </div>
    </form>
  )
}
