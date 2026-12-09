package com.hutka.backend.auth.dto;

import com.hutka.backend.auth.validation.BcryptPassword;
import com.hutka.backend.auth.validation.PhoneNumber;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "Введите имя") @Size(max = 100, message = "Имя не длиннее 100 символов") String firstName,
        @NotBlank(message = "Введите фамилию") @Size(max = 100, message = "Фамилия не длиннее 100 символов") String lastName,
        @NotBlank(message = "Введите email") @Email(message = "Введите корректный email")
        @Size(max = 254, message = "Email не длиннее 254 символов") String email,
        @NotBlank(message = "Введите номер телефона") @PhoneNumber
        @Size(max = 30, message = "Телефон не длиннее 30 символов") String phone,
        @NotNull(message = "Укажите дату рождения") @Past(message = "Дата рождения должна быть в прошлом") LocalDate birthDate,
        @NotBlank(message = "Введите пароль") @Size(min = 8, message = "Пароль должен содержать не менее 8 символов")
        @BcryptPassword String password
) {}
