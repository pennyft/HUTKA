package com.hutka.backend.partner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Раздел 10.6, 15: реквизиты для еженедельной выплаты — карта. Номер: 16–19 цифр (пробелы и дефисы допускаются и
 * удаляются; формат проверяет PartnerBankDetailsService).
 */
public record BankDetailsRequest(
        @NotBlank(message = "Введите номер карты")
        @Size(max = 30, message = "Номер карты не длиннее 30 символов с пробелами")
        @Pattern(regexp = "(?:[ -]*[0-9]){16,19}[ -]*", message = "Номер карты должен содержать от 16 до 19 цифр")
        String cardNumber,
        @NotBlank(message = "Введите имя держателя")
        @Size(min = 2, max = 100, message = "Имя держателя должно содержать от 2 до 100 символов")
        @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$", message = "Допустимы буквы, пробел, точка, дефис и апостроф")
        String holderName) {}
