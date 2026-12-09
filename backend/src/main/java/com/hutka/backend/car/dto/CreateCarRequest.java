package com.hutka.backend.car.dto;

import com.hutka.backend.car.enums.BookingMode;
import com.hutka.backend.car.enums.FuelType;
import com.hutka.backend.car.enums.Transmission;
import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Координаты в запросе не принимаются: они вычисляются на сервере по адресу (раздел 4.2).
 */
public record CreateCarRequest(
        @NotBlank(message = "Укажите марку") @Size(max = 64, message = "Марка не длиннее 64 символов") String make,
        @NotBlank(message = "Укажите модель") @Size(max = 64, message = "Модель не длиннее 64 символов") String model,
        @NotNull(message = "Укажите год выпуска") Integer year,
        @NotBlank(message = "Укажите госномер") @Size(max = 16, message = "Госномер не длиннее 16 символов") String plateNumber,
        @NotNull(message = "Укажите пробег") @PositiveOrZero(message = "Пробег не может быть отрицательным") Integer mileageKm,
        @NotNull(message = "Выберите тип топлива") FuelType fuelType,
        @NotNull(message = "Выберите коробку передач") Transmission transmission,
        @NotNull(message = "Укажите количество мест")
        @Min(value = 1, message = "Мест должно быть от 1 до 20")
        @Max(value = 20, message = "Мест должно быть от 1 до 20") Integer seats,
        @NotBlank(message = "Укажите тип кузова")
        @Size(max = 64, message = "Тип кузова не длиннее 64 символов") String bodyType,
        @NotBlank(message = "Укажите адрес")
        @Size(max = 255, message = "Адрес не длиннее 255 символов") String address,
        @NotNull(message = "Укажите цену за час") @Positive(message = "Цена должна быть больше нуля")
        @Digits(integer = 8, fraction = 2, message = "Цена: до 8 цифр до запятой и до двух после") BigDecimal pricePerHour,
        @Size(max = 2000, message = "Описание не длиннее 2000 символов") String description,
        @NotNull(message = "Добавьте фотографии") @Size(min = 5, max = 15, message = "Добавьте от 5 до 15 фотографий")
        List<@NotBlank(message = "Укажите ссылку на фото") @Size(max = 1024, message = "Ссылка на фото слишком длинная")
             @URL(regexp = "(?i)https?://[^/\\s?#]+[^\\s]*", message = "Укажите корректную ссылку на фото по HTTP или HTTPS")
             String> photos,
        @NotBlank(message = "Укажите номер техпаспорта")
        @Size(max = 64, message = "Номер техпаспорта не длиннее 64 символов") String techPassportNumber,
        @NotBlank(message = "Укажите номер полиса")
        @Size(max = 64, message = "Номер полиса не длиннее 64 символов") String insurancePolicyNumber,
        @NotNull(message = "Укажите дату окончания техосмотра") LocalDate inspectionExpiryDate,
        @Size(max = 16000, message = "Расписание слишком длинное") String availabilitySchedule,
        @NotNull(message = "Выберите режим бронирования") BookingMode bookingMode
) {}
