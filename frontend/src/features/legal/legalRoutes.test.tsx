import { renderToStaticMarkup } from 'react-dom/server'
import { matchRoutes, MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { publicRoutes } from '@/app/router/routes.public'
import RegisterPage from '@/features/auth/pages/RegisterPage'

describe('документы регистрации', () => {
  it.each([
    ['/terms', 'Условия использования HUTKA'],
    ['/privacy', 'Политика конфиденциальности HUTKA'],
  ])('открывает %s как публичный черновик', async (path, title) => {
    const route = matchRoutes(publicRoutes, path)?.at(-1)?.route
    const resolved = typeof route?.lazy === 'function' ? await route.lazy() : undefined
    const Component = resolved?.Component
    expect(Component).toBeDefined()
    if (!Component) return
    const html = renderToStaticMarkup(<MemoryRouter><Component /></MemoryRouter>)
    expect(html).toContain(title)
    expect(html).toContain('Черновик')
  })

  it('открывает документы отдельно, чтобы не сбрасывать форму', () => {
    const html = renderToStaticMarkup(<MemoryRouter><RegisterPage /></MemoryRouter>)
    expect(html).toMatch(/<a(?=[^>]*target="_blank")(?=[^>]*href="\/terms")[^>]*>/)
    expect(html).toMatch(/<a(?=[^>]*target="_blank")(?=[^>]*href="\/privacy")[^>]*>/)
  })

  it.each(['acceptedTerms', 'readPrivacy'])('показывает обязательный пустой чекбокс %s', (name) => {
    const html = renderToStaticMarkup(<MemoryRouter><RegisterPage /></MemoryRouter>)
    const input = html.match(new RegExp(`<input(?=[^>]*name="${name}")(?=[^>]*type="checkbox")[^>]*>`))?.[0]
    expect(input).toContain('required')
    expect(input).not.toContain('checked=')
  })
})
