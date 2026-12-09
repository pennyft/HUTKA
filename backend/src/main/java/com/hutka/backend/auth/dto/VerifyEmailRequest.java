package com.hutka.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(
        @NotBlank(message = "Введите email") @Email(message = "Введите корректный email")
        @Size(max = 254, message = "Email не длиннее 254 символов") String email,
        @NotBlank(message = "Введите код")
        @Pattern(regexp = "\\d{6}", message = "Код должен состоять из 6 цифр") String code
) {}
