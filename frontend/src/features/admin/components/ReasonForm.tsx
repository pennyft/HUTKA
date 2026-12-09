import { useState } from 'react'
import { TextAreaField } from '@/features/support/components/FormFields'
import { Button } from '@/shared/ui/Button'
import { reasonProblem, REASON_MAX } from '../logic'

interface Props {
  label: string
  submitLabel: string
  loading: boolean
  onSubmit: (reason: string) => void
  onCancel: () => void
}

/** Встроенная форма причины для опасных действий (блокировка, отклонение): причина обязательна, до 500 символов. */
export function ReasonForm({ label, submitLabel, loading, onSubmit, onCancel }: Props) {
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)
  return (
    <div className="rounded-2xl border border-line bg-surface-2 p-3">
      <TextAreaField
        label={label}
        value={reason}
        error={error ?? undefined}
        hint={`До ${REASON_MAX} символов.`}
        rows={3}
        maxLength={REASON_MAX}
        onChange={(e) => {
          setReason(e.target.value)
          if (error) setError(reasonProblem(e.target.value))
        }}
      />
      <div className="mt-2 grid grid-cols-2 gap-3">
        <Button
          type="button"
          variant="dark"
          loading={loading}
          onClick={() => {
            const p = reasonProblem(reason)
            setError(p)
            if (!p) onSubmit(reason.trim())
          }}
        >
          {submitLabel}
        </Button>
        <Button type="button" variant="outline" disabled={loading} onClick={onCancel}>
          Отмена
        </Button>
      </div>
    </div>
  )
}
