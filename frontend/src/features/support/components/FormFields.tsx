import { useId, type ReactNode, type Ref, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'

const base = 'w-full rounded-xl border bg-surface px-3.5 py-3 text-sm text-fg placeholder:text-muted transition-colors focus:outline-none'
const ok = 'border-line focus:border-primary focus:ring-1 focus:ring-primary'
const bad = 'border-danger ring-1 ring-danger'

interface Common {
  label: string
  error?: string
  hint?: string
}

function Wrap({ label, error, hint, id, children }: Common & { id: string; children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-xs font-medium text-fg">
        {label}
      </label>
      {children}
      {hint && <p id={`${id}-hint`} className="mt-1 text-xs text-muted">{hint}</p>}
      {error && <p id={`${id}-error`} role="alert" className="mt-1 text-xs text-danger">{error}</p>}
    </div>
  )
}

/** Многострочное поле в стиле TextField. Совместимо с register() из react-hook-form (ref как проп). */
export function TextAreaField({ label, error, hint, id, ref, className = '', 'aria-describedby': describedBy, ...rest }: Common & TextareaHTMLAttributes<HTMLTextAreaElement> & { ref?: Ref<HTMLTextAreaElement> }) {
  const generatedId = useId()
  const fieldId = id ?? generatedId
  const description = [describedBy, hint && `${fieldId}-hint`, error && `${fieldId}-error`].filter(Boolean).join(' ') || undefined
  return (
    <Wrap label={label} error={error} hint={hint} id={fieldId}>
      <textarea {...rest} id={fieldId} ref={ref} aria-invalid={!!error} aria-describedby={description} className={`${base} resize-y ${error ? bad : ok} ${className}`} />
    </Wrap>
  )
}

/** Выпадающий список в стиле TextField. */
export function SelectField({ label, error, hint, id, ref, className = '', children, 'aria-describedby': describedBy, ...rest }: Common & SelectHTMLAttributes<HTMLSelectElement> & { ref?: Ref<HTMLSelectElement> }) {
  const generatedId = useId()
  const fieldId = id ?? generatedId
  const description = [describedBy, hint && `${fieldId}-hint`, error && `${fieldId}-error`].filter(Boolean).join(' ') || undefined
  return (
    <Wrap label={label} error={error} hint={hint} id={fieldId}>
      <select {...rest} id={fieldId} ref={ref} aria-invalid={!!error} aria-describedby={description} className={`${base} ${error ? bad : ok} ${className}`}>
        {children}
      </select>
    </Wrap>
  )
}
