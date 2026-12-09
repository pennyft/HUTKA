import { useQuery } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { bookingsApi } from '../api'
import { formatHazardRange, HAZARD_LABEL } from '../format'

interface Props {
  latitude: number | null
  longitude: number | null
  /** Корректное окно поездки; null, пока форма невалидна (тогда прогноз не запрашиваем) */
  window: { start: Date; end: Date } | null
}

function ForecastMessage({ children }: { children: string }) {
  return (
    <p className="rounded-2xl border border-line bg-surface px-4 py-3 text-sm text-muted" aria-live="polite">
      {children}
    </p>
  )
}

export function WeatherNotice({ latitude, longitude, window }: Props) {
  const from = window?.start.toISOString()
  const to = window?.end.toISOString()
  const hasCoordinates = latitude != null && longitude != null
  const { data, isPending, isError } = useQuery({
    queryKey: ['weather', 'window', latitude, longitude, from, to],
    enabled: !!from && !!to && hasCoordinates,
    staleTime: 5 * 60_000,
    retry: false,
    queryFn: ({ signal }) => bookingsApi.weatherWindow({ latitude, longitude, from: from!, to: to! }, signal),
  })

  if (!window) return null
  if (!hasCoordinates) {
    return <ForecastMessage>Прогноз для поездки недоступен. У автомобиля не указаны координаты.</ForecastMessage>
  }
  if (isPending) return <ForecastMessage>Загружаем прогноз на выбранное время…</ForecastMessage>
  if (isError || !data) return <ForecastMessage>Не удалось загрузить прогноз на выбранное время.</ForecastMessage>
  if (!data.available) {
    return (
      <ForecastMessage>
        {data.unavailableReason === 'beyond_horizon'
          ? 'Прогноз на выбранные даты появится ближе к поездке.'
          : 'Прогноз на выбранное время недоступен.'}
      </ForecastMessage>
    )
  }

  if (data.warnings.length === 0) {
    return (
      <ForecastMessage>
        {data.partial
          ? 'Прогноз покрывает часть поездки. На это время опасных погодных явлений не ожидается.'
          : 'Опасных погодных явлений в прогнозе на это время нет.'}
      </ForecastMessage>
    )
  }

  return (
    <div className="rounded-2xl border border-danger/40 bg-surface p-4" aria-live="polite">
      <p className="flex items-center gap-2 font-semibold text-fg">
        <TriangleAlert className="size-4 text-danger" aria-hidden />
        Возможна непогода во время поездки
      </p>
      <ul className="mt-2 space-y-1 text-sm text-fg">
        {data.warnings.map((w, i) => (
          <li key={`${w.hazard}-${w.startsAt}-${i}`}>
            <span className="font-medium">{HAZARD_LABEL[w.hazard] ?? w.hazard}</span>
            <span className="text-muted"> · {formatHazardRange(w.startsAt, w.endsAt)}</span>
          </li>
        ))}
      </ul>
      {data.partial && <p className="mt-2 text-sm text-muted">Прогноз покрывает только часть поездки.</p>}
      <p className="mt-2 text-xs text-muted">Прогноз справочный: решение о поездке остаётся за вами.</p>
    </div>
  )
}
