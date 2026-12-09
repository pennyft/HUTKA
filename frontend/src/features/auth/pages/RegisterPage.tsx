import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Link, useNavigate } from 'react-router'
import { authApi } from '../api'
import { ApiError, errorMessage, requestFieldErrors } from '@/api/errors'
import { Button } from '@/shared/ui/Button'
import { Checkbox, PasswordField, TextField } from '@/shared/ui/fields'
import { toast } from '@/shared/ui/toast'
import { getAge, isCalendarDate, todayIso } from '@/shared/lib/date'
import { emailSchema, newPasswordSchema, phoneSchema } from '@/shared/lib/inputValidation'

const schema = z.object({
  firstName: z.string().trim().min(1, 'Обязательное поле').max(100, 'Не больше 100 символов'),
  lastName: z.string().trim().min(1, 'Обязательное поле').max(100, 'Не больше 100 символов'),
  email: emailSchema,
  phone: phoneSchema,
  birthDate: z
    .string()
    .refine(isCalendarDate, 'Укажите корректную дату рождения')
    .refine((v) => getAge(v) >= 18, 'Вам должно быть не меньше 18 лет'),
  password: newPasswordSchema(8),
  acceptedTerms: z.boolean().refine((checked) => checked, 'Примите условия использования'),
  readPrivacy: z.boolean().refine((checked) => checked, 'Подтвердите ознакомление с политикой конфиденциальности'),
})
type FormValues = z.infer<typeof schema>

/** A2. Регистрация → POST /auth/register (200 без тела) → экран A3 с введённым email. */
export default function RegisterPage() {
  const navigate = useNavigate()
  const [maxBirthDate] = useState(() => todayIso())
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    mode: 'onTouched',
    defaultValues: { acceptedTerms: false, readPrivacy: false },
  })

  async function onSubmit(values: FormValues) {
    try {
      const { firstName, lastName, email, phone, birthDate, password } = values
      await authApi.register({ firstName, lastName, email, phone, birthDate, password })
      navigate('/verify-email', { state: { email: values.email } })
    } catch (e) {
      const fields = requestFieldErrors(e, ['firstName', 'lastName', 'email', 'phone', 'birthDate', 'password'])
      for (const [name, message] of Object.entries(fields)) {
        setError(name as keyof FormValues, { message })
      }
      if (e instanceof ApiError && e.status === 409) setError('email', { message: e.message })
      else if (!Object.keys(fields).length) toast.error(errorMessage(e))
    }
  }

  return (
    <>
      <div className="mb-7">
        <h1 className="text-2xl font-bold tracking-tight text-fg">Создать аккаунт</h1>
        <p className="mt-1 text-sm text-muted">Введите данные, чтобы присоединиться к HUTKA.</p>
      </div>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
          <TextField label="Имя" maxLength={100} autoComplete="given-name" error={errors.firstName?.message} {...register('firstName')} />
          <TextField label="Фамилия" maxLength={100} autoComplete="family-name" error={errors.lastName?.message} {...register('lastName')} />
        </div>
        <TextField label="Email" type="email" maxLength={254} placeholder="name@example.com" autoComplete="email" error={errors.email?.message} {...register('email')} />
        <TextField label="Телефон" type="tel" maxLength={30} placeholder="+375 29 123-45-67" autoComplete="tel" error={errors.phone?.message} {...register('phone')} />
        <TextField label="Дата рождения" type="date" max={maxBirthDate} autoComplete="bday" error={errors.birthDate?.message} {...register('birthDate')} />
        <PasswordField
          label="Пароль"
          placeholder="Введите пароль"
          autoComplete="new-password"
          hint="От 8 символов. Для кириллицы и эмодзи допустимая длина короче, чем для латиницы."
          error={errors.password?.message}
          {...register('password')}
        />
        <div className="space-y-3" role="group" aria-label="Документы HUTKA">
          <Checkbox required error={errors.acceptedTerms?.message} {...register('acceptedTerms')}>
            Я принимаю <Link to="/terms" target="_blank" rel="noopener" className="text-fg underline hover:opacity-80">условия использования</Link>.
          </Checkbox>
          <Checkbox required error={errors.readPrivacy?.message} {...register('readPrivacy')}>
            Я ознакомлен(а) с <Link to="/privacy" target="_blank" rel="noopener" className="text-fg underline hover:opacity-80">политикой конфиденциальности</Link>.
          </Checkbox>
        </div>
        <div className="pt-2">
          <Button type="submit" loading={isSubmitting}>
            {isSubmitting ? 'Создаём аккаунт…' : 'Создать аккаунт'}
          </Button>
        </div>
        <p className="pt-2 text-center text-sm text-muted">
          Уже есть аккаунт?{' '}
          <Link to="/login" className="font-medium text-fg underline hover:opacity-80">
            Войти
          </Link>
        </p>
      </form>
    </>
  )
}
