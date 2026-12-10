import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { TestResult } from './TestResult'

const baseResult = {
  attemptId: 'attempt-1',
  attemptNumber: 1,
  errorsCount: 2,
  passed: false,
  cycle: { maxAttempts: 3, attemptsLeft: 2, nextCycleAt: null },
  discount: null,
}

describe('TestResult', () => {
  it('показывает правильные варианты для ошибки и пропущенного вопроса', () => {
    const result = {
      ...baseResult,
      incorrectAnswers: [
        { questionId: 'q1', questionText: 'Первый вопрос', selectedAnswer: 'Выбранный вариант', correctAnswer: 'Правильный вариант' },
        { questionId: 'q2', questionText: 'Второй вопрос', selectedAnswer: null, correctAnswer: 'Ответ на второй вопрос' },
      ],
    }

    const html = renderToStaticMarkup(<MemoryRouter><TestResult result={result} /></MemoryRouter>)

    expect(html).toContain('Разбор ошибок')
    expect(html).toContain('Первый вопрос')
    expect(html).toContain('Выбранный вариант')
    expect(html).toContain('Правильный вариант')
    expect(html).toContain('Второй вопрос')
    expect(html).toContain('Без ответа')
    expect(html).toContain('Ответ на второй вопрос')
  })
})
