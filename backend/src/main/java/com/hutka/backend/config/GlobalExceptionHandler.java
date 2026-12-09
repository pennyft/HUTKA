package com.hutka.backend.config;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.hutka.backend.auth.service.EmailDeliveryException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Единый формат ошибок для фронтенда: {timestamp, status, message, fields?}.
 *
 * Наследуется от ResponseEntityExceptionHandler: он знает все стандартные исключения Spring MVC
 * (битый JSON, неверный тип параметра, неподдерживаемый метод и т.д.) и отдаёт для них 4xx.
 * Без этого общий @ExceptionHandler(Exception.class) превращал бы их в 500.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Object> handleResponseStatus(ResponseStatusException ex) {
        String message = ex.getReason() != null ? ex.getReason() : defaultMessage(ex.getStatusCode());
        if (ex instanceof RequestFieldException fieldError) {
            return invalid(message, Map.of(fieldError.field(), message));
        }
        return ResponseEntity.status(ex.getStatusCode()).body(body(ex.getStatusCode().value(), message));
    }

    @ExceptionHandler(EmailDeliveryException.class)
    public ResponseEntity<Object> handleEmailDelivery(EmailDeliveryException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(body(503, "Не удалось отправить письмо. Попробуйте позже"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body(403, "Доступ запрещён"));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.badRequest().body(body(400, "Ошибка валидации"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Нарушение целостности данных: {}", ex.getMostSpecificCause().getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body(409, "Конфликт данных"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(body(500, "Внутренняя ошибка сервера"));
    }

    // ---- переопределения для стандартных исключений Spring MVC ----

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));

        return invalid("Проверьте указанные поля", fields);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.getCause() instanceof JsonMappingException mapping) {
            String field = fieldPath(mapping);
            if (!field.isEmpty()) {
                String message = "Недопустимое значение";
                if (mapping instanceof UnrecognizedPropertyException) {
                    message = "Неизвестное поле";
                } else if (mapping instanceof MismatchedInputException mismatch) {
                    message = typeMessage(mismatch.getTargetType());
                }
                return invalid("Проверьте указанные поля", Map.of(field, message));
            }
        }
        return invalid("Не удалось прочитать данные запроса. Проверьте формат JSON", Map.of());
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex instanceof MethodArgumentTypeMismatchException argument) {
            return invalid("Проверьте параметры запроса", Map.of(argument.getName(), typeMessage(argument.getRequiredType())));
        }
        return super.handleTypeMismatch(ex, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return invalid("Проверьте параметры запроса", Map.of(ex.getParameterName(), "Укажите значение"));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.isForReturnValue()) {
            return super.handleHandlerMethodValidationException(ex, headers, status, request);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getParameterValidationResults().forEach(result -> {
            String name = result.getMethodParameter().getParameterName();
            if (name != null && !result.getResolvableErrors().isEmpty()) {
                String message = result.getResolvableErrors().getFirst().getDefaultMessage();
                fields.putIfAbsent(name, message == null ? "Недопустимое значение" : message);
            }
        });
        return invalid("Проверьте параметры запроса", fields);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (statusCode.is5xxServerError()) {
            log.error("Ошибка обработки запроса", ex);
        } else {
            log.debug("{} {}: {}", statusCode.value(), request.getDescription(false), ex.getClass().getSimpleName());
        }
        return ResponseEntity.status(statusCode).headers(headers)
                .body(body(statusCode.value(), defaultMessage(statusCode)));
    }

    // ---- helpers ----

    private static ResponseEntity<Object> invalid(String message, Map<String, String> fields) {
        Map<String, Object> result = body(400, message);
        if (!fields.isEmpty()) {
            result.put("fields", fields);
        }
        return ResponseEntity.badRequest().body(result);
    }

    private static String fieldPath(JsonMappingException mapping) {
        StringBuilder path = new StringBuilder();
        for (JsonMappingException.Reference reference : mapping.getPath()) {
            if (reference.getFieldName() != null) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    private static String typeMessage(@Nullable Class<?> type) {
        if (type == String.class) return "Введите текст";
        if (type == UUID.class) return "Укажите корректный идентификатор";
        if (type == Instant.class) return "Укажите дату и время с часовым поясом";
        if (type == LocalDate.class) return "Укажите дату в формате ГГГГ-ММ-ДД";
        if (type == YearMonth.class) return "Укажите месяц в формате ГГГГ-ММ";
        if (type == Boolean.class || type == boolean.class) return "Выберите «да» или «нет»";
        if (type == Integer.class || type == int.class || type == Long.class || type == long.class) {
            return "Введите целое число";
        }
        if (type != null && (Number.class.isAssignableFrom(type) || type == double.class || type == float.class)) {
            return "Введите число";
        }
        if (type != null && type.isEnum()) return "Выберите значение из списка";
        if (type != null && (type.isArray() || Collection.class.isAssignableFrom(type))) return "Передайте список значений";
        return "Недопустимое значение";
    }

    private static String defaultMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Некорректный запрос";
            case 404 -> "Ресурс не найден";
            case 405 -> "Метод не поддерживается";
            case 415 -> "Неподдерживаемый тип содержимого";
            default -> status.is5xxServerError() ? "Внутренняя ошибка сервера" : "Ошибка запроса";
        };
    }

    private static Map<String, Object> body(int status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status);
        body.put("message", message);
        return body;
    }
}
