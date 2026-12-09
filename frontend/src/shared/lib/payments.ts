export type PaymentKind = 'trip_charge' | 'damage_charge' | 'refund'

export const PAYMENT_KIND_LABEL: Record<PaymentKind, string> = {
  trip_charge: 'Списание за поездку',
  damage_charge: 'Списание ущерба',
  refund: 'Возврат арендатору',
}
