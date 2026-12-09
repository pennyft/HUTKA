import { useState, type FormEvent } from 'react'
import { errorMessage, requestFieldErrors } from '@/api/errors'
import { formatDateTime } from '@/shared/lib/format'
import { Button } from '@/shared/ui/Button'
import { TextField } from '@/shared/ui/fields'
import { Skeleton } from '@/shared/ui/Skeleton'
import { useSaveSettings, useSettings } from '../settings/hooks'
import { buildSettingsBody, isEmptyBody, settingsProblems, toValues, type SettingsValues } from '../settings/logic'

/**
 * AD19. Настройки платформы: комиссия (0–100 %), порог рейтинга (1–5) и минимальное число оценок (не меньше 1): ниже порога при достаточном
 * числе оценок бронирование арендатору недоступно. GET и PATCH /admin/settings. Процент комиссии хранится в каждой записи комиссии, поэтому
 * смена значения не меняет уже начисленное. Управления городами и лимитами в API нет.
 */
export default function AdminSettingsPage() {
  const { data, isPending, isError, error, refetch } = useSettings()
  const save = useSaveSettings()
  const [draft, setDraft] = useState<Partial<SettingsValues>>({})
  const [errors, setErrors] = useState<Partial<Record<keyof SettingsValues, string>>>({})
  const [note, setNote] = useState<string | null>(null)

  if (isPending) return <div className="mx-auto max-w-xl px-4 pt-6"><Skeleton className="h-72 rounded-3xl" aria-hidden /></div>
  if (!data) {
    return (
      <div className="mx-auto max-w-xl px-4 pb-10 pt-6">
        <div className="rounded-3xl border border-line bg-surface p-8">
          <h1 className="text-lg font-bold text-fg">Не удалось загрузить настройки</h1>
          <p className="mt-1 text-sm text-muted">{isError ? errorMessage(error) : ''}</p>
          <div className="mt-5">
            <Button variant="dark" onClick={() => refetch()} className="sm:w-auto">
              Повторить
            </Button>
          </div>
        </div>
      </div>
    )
  }

  const v = { ...toValues(data), ...draft }
  const problems = settingsProblems(v)
  const body = Object.keys(problems).length === 0 ? buildSettingsBody(data, v) : null
  const dirty = body === null || !isEmptyBody(body)
  const validateField = (field: keyof SettingsValues) =>
    setErrors((previous) => ({ ...previous, [field]: problems[field] }))
  const set = (patch: Partial<SettingsValues>) => {
    setDraft((previous) => ({ ...previous, ...patch }))
    setErrors({})
    setNote(null)
    if (save.isError) save.reset()
  }

  function submit(e: FormEvent) {
    e.preventDefault()
    setErrors(problems)
    if (!body) return
    if (isEmptyBody(body)) {
      setNote('Вы ничего не изменили.')
      return
    }
    save.mutate(body, {
      onSuccess: () => setDraft({}),
      onError: (error) => setErrors(requestFieldErrors(error, ['commissionPercent', 'minRatingThreshold', 'minRatingsCount'])),
    })
  }

  return (
    <div className="mx-auto max-w-xl space-y-5 px-4 pb-10 pt-6">
      <header>
        <h1 className="text-2xl font-bold tracking-tight text-fg">Настройки платформы</h1>
        {data.updatedAt && (
          <p className="mt-1 text-sm text-muted">
            Изменено {formatDateTime(data.updatedAt)}
            {data.updatedByAdminId && <> администратором {data.updatedByAdminId.slice(0, 8)}</>}
          </p>
        )}
      </header>

      <form onSubmit={submit} noValidate className="space-y-5 rounded-3xl border border-line bg-surface p-5">
        <TextField
          label="Комиссия платформы, %"
          inputMode="decimal"
          value={v.commissionPercent}
          onChange={(e) => set({ commissionPercent: e.target.value })}
          onBlur={() => validateField('commissionPercent')}
          error={errors.commissionPercent}
          disabled={save.isPending}
          hint="От 0 до 100."
          placeholder="12,5"
        />
        <TextField
          label="Порог рейтинга арендатора"
          inputMode="decimal"
          value={v.minRatingThreshold}
          onChange={(e) => set({ minRatingThreshold: e.target.value })}
          onBlur={() => validateField('minRatingThreshold')}
          error={errors.minRatingThreshold}
          disabled={save.isPending}
          hint="От 1 до 5."
          placeholder="3,5"
        />
        <TextField
          label="Минимум оценок для применения порога"
          inputMode="numeric"
          value={v.minRatingsCount}
          onChange={(e) => set({ minRatingsCount: e.target.value })}
          onBlur={() => validateField('minRatingsCount')}
          error={errors.minRatingsCount}
          disabled={save.isPending}
          hint="Целое число от 1."
        />
        {((save.isError && !Object.values(errors).some(Boolean)) || note) && (
          <p role="alert" className="rounded-xl border border-danger/40 bg-surface-2 p-3 text-sm text-fg">
            {save.isError ? errorMessage(save.error) : note}
          </p>
        )}
        <Button type="submit" variant="dark" loading={save.isPending} disabled={!dirty}>
          Сохранить
        </Button>
      </form>
    </div>
  )
}
