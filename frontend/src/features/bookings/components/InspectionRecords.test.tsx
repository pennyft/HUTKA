import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { InspectionRecords } from './InspectionRecords'

describe('записи осмотра машины', () => {
  it('показывает показания, повреждения, фото и адрес обеим сторонам', () => {
    const html = renderToStaticMarkup(<InspectionRecords booking={{
      pickupInspection: { odometerKm: 82750, fuelOrChargePercent: 60, existingDamage: 'Царапина на бампере' },
      returnInspection: { odometerKm: 82800, fuelOrChargePercent: 0 },
      photosBefore: ['https://example.com/before.jpg'],
      photosAfter: ['https://example.com/after.jpg'],
      returnAddress: 'Минск, пр. Независимости, 1',
    }} />)
    expect(html).toContain('При получении')
    expect(html).toContain('При возврате')
    expect(html).toContain('Царапина на бампере')
    expect(html).toContain('60%')
    expect(html).toContain('>0%</dd>')
    expect(html).toContain('https://example.com/before.jpg')
    expect(html).toContain('https://example.com/after.jpg')
    expect(html).toContain('Минск, пр. Независимости, 1')
  })

  it('сохраняет старые фото, когда показания не записывались', () => {
    const html = renderToStaticMarkup(<InspectionRecords booking={{ photosBefore: ['https://example.com/before.jpg'], photosAfter: [] }} />)
    expect(html).toContain('https://example.com/before.jpg')
    expect(html).not.toContain('Повреждения при получении')
    expect(html).not.toContain('Топливо или заряд')
  })
})
