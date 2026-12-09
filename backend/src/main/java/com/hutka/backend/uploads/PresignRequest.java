package com.hutka.backend.uploads;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** POST /uploads/presign. size: размер файла в байтах после сжатия на клиенте (проверяется по app.uploads.max-bytes). */
public record PresignRequest(
        @NotNull(message = "Укажите назначение фотографии") UploadFolder folder,
        @NotNull(message = "Укажите размер фотографии")
        @Positive(message = "Размер фотографии должен быть больше нуля") Long size) {}
