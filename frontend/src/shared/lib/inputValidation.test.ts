import { describe, expect, it } from 'vitest'
import { emailSchema, newPasswordSchema, phoneSchema } from './inputValidation'
import { isCalendarDate } from './date'

describe('типы данных в формах', () => {
  it('принимает форматированный номер и отклоняет буквы и неполный номер', () => {
    expect(phoneSchema.safeParse('+375 (29) 123-45-67').success).toBe(true)
    expect(phoneSchema.safeParse('+48 512 345 678').success).toBe(true)
    expect(phoneSchema.safeParse('+375 29 123-45').success).toBe(false)
    expect(phoneSchema.safeParse('+375 29 123-45-67 вн. 2').success).toBe(false)
  })

  it('обрезает пробелы у email и отклоняет слишком длинный пароль в UTF-8', () => {
    expect(emailSchema.parse('  mail@example.com ')).toBe('mail@example.com')
    expect(newPasswordSchema(8).safeParse('я'.repeat(36)).success).toBe(true)
    expect(newPasswordSchema(8).safeParse('я'.repeat(37)).success).toBe(false)
    expect(newPasswordSchema(8).safeParse(' '.repeat(8)).success).toBe(false)
  })

  it('отличает реальную дату от нормализованной браузером', () => {
    expect(isCalendarDate('2024-02-29')).toBe(true)
    expect(isCalendarDate('2025-02-29')).toBe(false)
    expect(isCalendarDate('1998-04-31')).toBe(false)
  })
})
