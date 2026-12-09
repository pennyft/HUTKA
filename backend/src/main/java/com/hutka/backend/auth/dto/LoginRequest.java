package com.hutka.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Введите email") @Email(message = "Введите корректный email")
        @Size(max = 254, message = "Email не длиннее 254 символов") String email,
        @NotBlank(message = "Введите пароль") @Size(max = 4096, message = "Пароль слишком длинный") String password
) {}
