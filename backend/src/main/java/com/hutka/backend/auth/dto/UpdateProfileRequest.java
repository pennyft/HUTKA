package com.hutka.backend.auth.dto;

import com.hutka.backend.auth.validation.PhoneNumber;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Раздел 2, 23.6: PATCH /users/me. Все поля необязательны, но хотя бы одно должно быть задано (проверяет UserService).
 * Email и дата рождения не редактируются.
 */
public record UpdateProfileRequest(
        @Pattern(regexp = "(?Us).*\\S.*", message = "Введите имя")
        @Size(max = 100, message = "Имя не длиннее 100 символов") String firstName,
        @Pattern(regexp = "(?Us).*\\S.*", message = "Введите фамилию")
        @Size(max = 100, message = "Фамилия не длиннее 100 символов") String lastName,
        @PhoneNumber @Size(max = 30, message = "Телефон не длиннее 30 символов") String phone
) {}
