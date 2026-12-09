import { z } from 'zod'

export const emailSchema = z.string().trim().min(1, 'Введите email')
  .max(254, 'Не больше 254 символов').email('Введите корректный email')

export const phoneSchema = z.string().trim().min(1, 'Введите номер телефона').max(30, 'Не больше 30 символов')
  .refine((phone) => {
    if (!/^\+?[0-9 ().-]+$/.test(phone)) return false
    const digits = phone.replace(/\D/g, '')
    return digits.startsWith('375') ? digits.length === 12 : digits.length >= 8 && digits.length <= 15
  }, 'Введите корректный номер телефона. Например, +375 29 123-45-67')

export function newPasswordSchema(minimum: number) {
  return z.string()
    .refine((password) => password.trim().length > 0, 'Введите пароль')
    .refine((password) => password.length >= minimum, `Не меньше ${minimum} символов`)
    .refine((password) => new TextEncoder().encode(password).length <= 72,
      'Пароль слишком длинный. Сократите его или используйте меньше многобайтовых символов')
}
