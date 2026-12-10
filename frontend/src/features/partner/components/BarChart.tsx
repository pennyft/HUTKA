import { barFractions } from '../analyticsLogic'

export interface Bar {
  key: string
  label: string
  value: number
}

interface Props {
  bars: Bar[]
  /** Название графика для скринридера. */
  title: string
  format: (value: number) => string
}

/**
 * Высота столбца пропорциональна максимальному модулю. Отрицательные столбцы идут вниз от нулевой линии.
 * Для скринридера рядом скрытый список «подпись: значение».
 */
export function BarChart({ bars, title, format }: Props) {
  const fractions = barFractions(bars.map((b) => Math.abs(b.value)))
  const empty = bars.every((b) => b.value === 0)
  const signed = bars.some((b) => b.value < 0)
  const dense = bars.length > 7
  const showValues = bars.length <= 4
  return (
    <figure aria-label={title} className="rounded-3xl border border-line bg-surface p-4">
      <figcaption className="mb-3 text-sm font-semibold text-fg">{title}</figcaption>
      {empty ? (
        <p className="py-8 text-center text-sm text-muted">За этот период данных пока нет.</p>
      ) : (
        <>
          <div aria-hidden className={`relative flex items-end gap-1.5 ${signed ? 'h-52' : 'h-40'}`}>
            {signed && <div className="absolute inset-x-0 top-1/2 border-t border-line" />}
            {bars.map((b, i) => {
              const height = `${Math.max(fractions[i] * 100, b.value !== 0 ? 3 : 0)}%`
              return (
                <div key={b.key} title={`${b.label}: ${format(b.value)}`} className="flex h-full min-w-0 flex-1 flex-col text-center">
                  <div className="flex min-h-0 flex-1 flex-col justify-end">
                    {b.value > 0 && (
                      <>
                        {showValues && <span className="mb-0.5 shrink-0 text-[10px] text-muted">{format(b.value)}</span>}
                        <div className="w-full rounded-t-md bg-primary" style={{ height }} />
                      </>
                    )}
                  </div>
                  {signed && (
                    <div className="flex min-h-0 flex-1 flex-col">
                      {b.value < 0 && (
                        <>
                          <div className="w-full rounded-b-md bg-danger" style={{ height }} />
                          {showValues && <span className="mt-0.5 shrink-0 text-[10px] text-muted">{format(b.value)}</span>}
                        </>
                      )}
                    </div>
                  )}
                </div>
              )
            })}
          </div>
          <div aria-hidden className={`mt-1 flex gap-1.5 ${dense ? 'justify-between' : ''}`}>
            {(dense ? [bars[0], bars[Math.floor(bars.length / 2)], bars[bars.length - 1]] : bars).map((b) => (
              <span key={b.key} className={`text-center text-xs text-muted ${dense ? '' : 'min-w-0 flex-1'}`}>
                {b.label}
              </span>
            ))}
          </div>
          <details className="mt-3 text-xs text-muted">
            <summary className="cursor-pointer">Значения по датам</summary>
            <dl className="mt-2 max-h-40 space-y-1 overflow-y-auto">
              {bars.map((b) => (
                <div key={b.key} className="flex justify-between gap-2">
                  <dt>{b.label}</dt><dd>{format(b.value)}</dd>
                </div>
              ))}
            </dl>
          </details>
        </>
      )}
    </figure>
  )
}
