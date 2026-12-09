package com.hutka.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
        @NotBlank(message = "Введите email") @Email(message = "Введите корректный email")
        @Size(max = 254, message = "Email не длиннее 254 символов") String email
) {}
