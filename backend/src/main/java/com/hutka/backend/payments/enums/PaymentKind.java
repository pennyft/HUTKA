package com.hutka.backend.payments.enums;

/**
 * Вид платёжной операции.
 * trip_charge — списание за поездку (15: «списывается при завершении поездки»);
 * damage_charge — списание с арендатора признанной суммы ущерба по решению администратора (16.6);
 * refund — возврат денег арендатору по решению администратора; хранится с отрицательными суммами (см. V16).
 * Залог (deposit_hold / deposit_capture / deposit_release) по-прежнему не реализован.
 */
public enum PaymentKind {
    trip_charge, damage_charge, refund
}
