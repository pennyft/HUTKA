import { renderToStaticMarkup } from 'react-dom/server'
import { expect, it } from 'vitest'
import { BarChart } from './BarChart'

it('keeps the long-period axis readable and retains the exact values by date', () => {
  const bars = Array.from({ length: 30 }, (_, index) => ({
    key: String(index),
    label: `${String(index + 1).padStart(2, '0')}.11`,
    value: index === 6 ? 0.35 : 0,
  }))
  const chart = renderToStaticMarkup(<BarChart bars={bars} title="Комиссия" format={(value) => `${value} BYN`} />)
  const [axis, details] = chart.split('<details')

  expect(axis).toContain('>01.11</span>')
  expect(axis).toContain('>16.11</span>')
  expect(axis).toContain('>30.11</span>')
  expect(axis).not.toContain('>07.11</span>')
  expect(details).toContain('<dt>07.11</dt><dd>0.35 BYN</dd>')
})
