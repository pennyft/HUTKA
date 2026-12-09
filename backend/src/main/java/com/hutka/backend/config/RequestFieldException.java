package com.hutka.backend.config;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Ошибка поля, для проверки которого нужны правила предметной области. */
public class RequestFieldException extends ResponseStatusException {

    private final String field;

    public RequestFieldException(String field, String message) {
        super(HttpStatus.BAD_REQUEST, message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
