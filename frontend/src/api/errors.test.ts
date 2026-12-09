import { describe, expect, it } from 'vitest'
import { ApiError, errorMessage, requestFieldErrors } from './errors'

describe('ошибки формы от API', () => {
  const error = new ApiError(400, 'Ошибка валидации', { email: 'Укажите email', phone: 'Неверный номер' })

  it('передаёт форме только ошибки её полей', () => {
    expect(requestFieldErrors(error, ['email', 'password'])).toEqual({ email: 'Укажите email' })
  })

  it('не скрывает детали в экранах с общим сообщением', () => {
    expect(errorMessage(error)).toBe('Укажите email. Неверный номер')
    expect(errorMessage(new ApiError(409, 'Бронь занята'))).toBe('Бронь занята')
  })
})
