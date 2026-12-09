import type { ReactNode } from 'react'

export function SimulatedMoneyBadge() {
  return (
    <span className="inline-flex rounded-full border border-line bg-accent px-2 py-0.5 text-xs font-semibold text-accent-fg">
      Тестовая операция
    </span>
  )
}

export function SimulatedMoneyNotice({ children }: { children: ReactNode }) {
  return <p className="rounded-xl border border-line bg-surface-2 p-3 text-sm font-medium text-fg">{children}</p>
}
