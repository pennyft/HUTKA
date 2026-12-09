package com.hutka.backend.adminapi.dto;

import com.hutka.backend.auth.validation.BcryptPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminChangePasswordRequest(
        @NotBlank(message = "Введите текущий пароль")
        @Size(max = 4096, message = "Текущий пароль слишком длинный") String currentPassword,
        @NotBlank(message = "Введите новый пароль")
        @Size(min = 12, message = "Пароль администратора должен содержать не менее 12 символов")
        @BcryptPassword String newPassword) {}
