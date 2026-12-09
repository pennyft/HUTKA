export function isCalendarDate(iso: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso) || iso.startsWith('0000')) return false
  const date = new Date(`${iso}T00:00:00Z`)
  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === iso
}

/** Полных лет на дату now по дате рождения в формате YYYY-MM-DD. Некорректная дата даёт 0. */
export function getAge(birthIso: string, now: Date = new Date()): number {
  if (!isCalendarDate(birthIso)) return 0
  const [y, mo, d] = birthIso.split('-').map(Number)
  let age = now.getFullYear() - y
  const before = now.getMonth() + 1 < mo || (now.getMonth() + 1 === mo && now.getDate() < d)
  if (before) age--
  return age
}

/** Сегодняшняя дата для атрибута max у <input type="date"> (локальная, YYYY-MM-DD). */
export function todayIso(now: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${p(now.getMonth() + 1)}-${p(now.getDate())}`
}
