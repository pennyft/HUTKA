import { CircleAlert, CircleCheck } from 'lucide-react'
import { Link } from 'react-router'
import { formatDateTime } from '@/shared/lib/format'
import { errorsText } from '../logic'
import { PDD_RULES } from '../rules'
import type { PddResult } from '../types'

const primaryLink = 'inline-block rounded-xl bg-primary px-4 py-2.5 text-sm font-semibold text-primary-fg transition-colors hover:bg-primary-hover'
const outlineLink = 'inline-block rounded-xl border border-line bg-surface px-4 py-2.5 text-sm font-semibold text-fg transition-colors hover:bg-surface-2'

/** Итог после POST /pddtest/attempts. */
export function TestResult({ result }: { result: PddResult }) {
  const { passed, errorsCount, discount, cycle, incorrectAnswers = [] } = result
  return (
    <div className="rounded-3xl border border-line bg-surface p-8">
      {passed ? <CircleCheck className="mb-3 size-8 text-fg" aria-hidden /> : <CircleAlert className="mb-3 size-8 text-danger" aria-hidden />}
      <h1 className="text-2xl font-bold tracking-tight text-fg">{passed ? 'Тест сдан' : 'Тест не сдан'}</h1>
      <p className="mt-2 text-sm text-muted">
        {errorsText(errorsCount)}. Проходной результат: не больше {PDD_RULES.maxErrors}.
      </p>
      {passed && discount && (
        <p className="mt-3 text-sm text-fg">
          Скидка {discount.percent}% действует до {formatDateTime(discount.expiresAt)}. Если вы забронируете машину до этого времени, скидка учтётся при расчёте поездки.
        </p>
      )}
      {!passed && (
        <p className="mt-3 text-sm text-muted">
          {cycle.attemptsLeft > 0
            ? `Осталось попыток: ${cycle.attemptsLeft} из ${cycle.maxAttempts}.`
            : cycle.nextCycleAt
              ? `Попытки закончились. Новый цикл откроется ${formatDateTime(cycle.nextCycleAt)}.`
              : 'Попытки в этом цикле закончились.'}
        </p>
      )}
      <div className="mt-6 flex flex-wrap gap-3">
        {passed && (
          <Link to="/cars" className={primaryLink}>
            Выбрать машину
          </Link>
        )}
        <Link to="/app/pdd" className={passed ? outlineLink : primaryLink}>
          К результатам
        </Link>
      </div>
      {incorrectAnswers.length > 0 && (
        <section className="mt-8 border-t border-line pt-6">
          <h2 className="text-lg font-semibold text-fg">Разбор ошибок</h2>
          <ul className="mt-2 divide-y divide-line">
            {incorrectAnswers.map(({ questionId, questionText, selectedAnswer, correctAnswer }) => (
              <li key={questionId} className="py-4 text-sm">
                <p className="font-semibold text-fg">{questionText}</p>
                <dl className="mt-3 grid gap-2">
                  <div>
                    <dt className="text-muted">Ваш ответ</dt>
                    <dd className="text-fg">{selectedAnswer ?? 'Без ответа'}</dd>
                  </div>
                  <div>
                    <dt className="text-muted">Правильный ответ</dt>
                    <dd className="font-medium text-fg">{correctAnswer}</dd>
                  </div>
                </dl>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
