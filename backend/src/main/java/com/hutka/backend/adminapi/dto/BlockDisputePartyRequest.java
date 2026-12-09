package com.hutka.backend.adminapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /admin/disputes/{id}/block: заблокировать одну из сторон спора (арендатора брони или партнёра-владельца машины). */
public record BlockDisputePartyRequest(
        @NotNull(message = "Выберите сторону для блокировки") Side party,
        @NotBlank(message = "Укажите причину") @Size(max = 500, message = "Причина не длиннее 500 символов") String reason) {

    public enum Side { renter, partner }
}
