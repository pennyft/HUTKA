package com.hutka.backend.adminapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminLoginRequest(
        @NotBlank(message = "Введите email") @Size(max = 254, message = "Email не длиннее 254 символов") String email,
        @NotBlank(message = "Введите пароль") @Size(max = 4096, message = "Пароль слишком длинный") String password
) {}
