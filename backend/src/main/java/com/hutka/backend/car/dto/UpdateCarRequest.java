package com.hutka.backend.car.dto;

import com.hutka.backend.car.enums.BookingMode;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;
import java.util.List;

/** Раздел 10.3. Поля, равные null, не изменяются. */
public record UpdateCarRequest(
        @Size(max = 2000, message = "Описание не длиннее 2000 символов") String description,
        @Positive(message = "Цена должна быть больше нуля")
        @Digits(integer = 8, fraction = 2, message = "Цена: до 8 цифр до запятой и до двух после") BigDecimal pricePerHour,
        @Size(min = 5, max = 15, message = "Добавьте от 5 до 15 фотографий")
        List<@NotBlank(message = "Укажите ссылку на фото") @Size(max = 1024, message = "Ссылка на фото слишком длинная")
             @URL(regexp = "(?i)https?://[^/\\s?#]+[^\\s]*", message = "Укажите корректную ссылку на фото по HTTP или HTTPS")
             String> photos,
        @Pattern(regexp = "(?Us).*\\S.*", message = "Укажите адрес")
        @Size(max = 255, message = "Адрес не длиннее 255 символов") String address,
        @Size(max = 16000, message = "Расписание слишком длинное") String availabilitySchedule,
        BookingMode bookingMode,
        @Size(max = 20000, message = "История обслуживания не длиннее 20 000 символов") String serviceHistory
) {}
