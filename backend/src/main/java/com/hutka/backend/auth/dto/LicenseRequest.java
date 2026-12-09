package com.hutka.backend.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record LicenseRequest(
        @NotBlank(message = "Введите номер водительского удостоверения")
        @Size(max = 32, message = "Номер удостоверения не длиннее 32 символов") String licenseNumber,
        @NotNull(message = "Укажите дату выдачи")
        @PastOrPresent(message = "Дата выдачи не может быть в будущем") LocalDate licenseIssueDate
) {}
