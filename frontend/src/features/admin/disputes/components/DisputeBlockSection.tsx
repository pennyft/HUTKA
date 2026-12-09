import { useState } from 'react'
import { Button } from '@/shared/ui/Button'
import { Pill } from '../../components/Pills'
import { ReasonForm } from '../../components/ReasonForm'
import { useBlockDisputeParty } from '../hooks'
import { PARTY_GENITIVE, PARTY_LABEL } from '../logic'
import type { AdminDisputeDetail, DisputeParty } from '../types'

const SIDES: DisputeParty[] = ['renter', 'partner']

/**
 * Блокировка сторон спора. Отдельное действие, а не часть решения: оно доступно и по открытому, и по решённому спору, а если сторона
 * уже заблокирована, вердикт из-за этого не страдает. Причина обязательна (до 500 символов). Заблокированный не может войти,
 * его выданные токены перестают работать. POST /admin/disputes/{id}/block.
 */
export function DisputeBlockSection({ d }: { d: AdminDisputeDetail }) {
  const block = useBlockDisputeParty(d.id)
  const [party, setParty] = useState<DisputeParty | null>(null)

  return (
    <section aria-labelledby="dispute-block" className="rounded-3xl border border-line bg-surface p-5">
      <h2 id="dispute-block" className="mb-1 font-bold text-fg">
        Блокировка сторон
      </h2>
      <p className="mb-2 text-xs text-muted">Заблокированный не сможет войти, его выданные токены перестанут работать.</p>
      <ul className="divide-y divide-line">
        {SIDES.map((side) => {
          const p = d[side]
          return (
            <li key={side} className="py-2.5">
              <div className="flex flex-wrap items-center justify-between gap-3 text-sm">
                <span className="flex flex-wrap items-center gap-2">
                  <span className="text-muted">{PARTY_LABEL[side]}</span>
                  <span className="font-medium text-fg">{p.name ?? 'профиль'}</span>
                  {p.blocked && <Pill warn>Заблокирован</Pill>}
                </span>
                {!p.blocked && party !== side && (
                  <Button variant="outline" onClick={() => setParty(side)} className="sm:w-auto">
                    Заблокировать
                  </Button>
                )}
              </div>
              {party === side && !p.blocked && (
                <div className="mt-2">
                  <ReasonForm
                    label={`Причина блокировки ${PARTY_GENITIVE[side]}`}
                    submitLabel="Заблокировать"
                    loading={block.isPending}
                    onSubmit={(reason) => block.mutate({ party: side, reason }, { onSuccess: () => setParty(null) })}
                    onCancel={() => setParty(null)}
                  />
                </div>
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
