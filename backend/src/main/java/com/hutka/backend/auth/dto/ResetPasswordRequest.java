package com.hutka.backend.auth.dto;

import com.hutka.backend.auth.validation.BcryptPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Укажите код восстановления")
        @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}",
                message = "Ссылка для восстановления недействительна") String token,
        @NotBlank(message = "Введите новый пароль")
        @Size(min = 8, message = "Пароль должен содержать не менее 8 символов")
        @BcryptPassword String newPassword
) {}
